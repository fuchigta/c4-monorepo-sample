package trial.app;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Method;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.RecordComponent;
import java.lang.reflect.Type;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.web.context.WebApplicationContext;

import net.unit8.raoh.Ok;
import net.unit8.raoh.decode.Decoder;
import souther.runtime.Option;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.JsonNodeFactory;
import trial.出張.下書き;
import trial.出張.出張期間;
import trial.出張.出張申請;
import trial.出張.却下済み;
import trial.出張.承認ルート;
import trial.出張.承認済み;
import trial.出張.提出済み;
import trial.出張.権限なし;
import trial.出張.理由が必要;
import trial.出張.社員が見つからない;

/**
 * OpenAPI の schema（{@code WireSchemas} の手写し）を、Souther が生成した型からリフレクションで辿った形と
 * 全フィールドについて突き合わせる。代表ケースの応答を見る {@link WireContractTest} と違い、通らない経路の
 * 型・リクエスト側の型・値の型と制約まで見る。
 *
 * <p>拠り所にしているのは Souther の仕様に書かれた JVM 出力とエンコードの規則で、Souther の内部形式ではない:
 * <ul>
 *   <li>積の data は record（コンポーネントがフィールド、宣言順）、和は sealed interface（souther doc jvm-product / jvm-sum）。</li>
 *   <li>newtype は中身の素の値、{@code T?} は None ならキーを省く、全ケースが unit の和は名前の文字列、
 *       それ以外の和は {@code "type"} にケース名を書いたオブジェクト（souther doc encoder-derivation / sum-discrimination）。
 *       デコーダも同じ形を読む（round-trip）ので、この検査は応答と入力の両方に効く。</li>
 *   <li>キーとケース名の英訳は {@link EnglishWire} の対応表から引く（ここに表を写さない）。</li>
 * </ul>
 *
 * <p>newtype の制約（invariant）はリフレクションでは読めない（Souther は不変条件の本文を CLASS 保持の内部注釈に
 * しか残さない）。そこで生成デコーダに境界の値を投げ、schema の minLength / pattern / minimum などの判定と
 * 一致するかを比べる。
 *
 * <p>見ないもの: 説明・例（文書）、複数フィールドにまたがる不変条件（出張期間の 逆転しない は description だけ）、
 * 空白だけの文字列（{@link #STRING_SAMPLES}）、
 * モデルにない境界の形（{@link #BOUNDARY_ONLY}。WireContractTest が見る）。
 */
@SpringBootTest(properties = "notifier.base-url=")
class WireSchemaCoverageTest {

    /** 判別子のキー。生成エンコーダ／デコーダの約束で、EnglishWire でも日英で同じ。 */
    private static final String TYPE = "type";

    private static final String REF = "#/components/schemas/";

    /** ケース名（EnglishWire の type の表）からは名前が決まらない型の component 名。 */
    private static final Map<Class<?>, String> NAMES = Map.of(
            出張期間.class, "Period",
            承認ルート.class, "Route",
            ReviewDecision.class, "Decision");

    /** モデルから辿らない、境界（Java）が決めている component。ここでは見ず、WireContractTest が応答で見る。 */
    private static final Set<String> BOUNDARY_ONLY = Set.of(
            "ReviewBody", "Issue", "InvalidInput", "StoredTravelRequest", "NotFound", "AlreadyReviewed");

    @Autowired
    WebApplicationContext context;

    private JsonNode schemas;
    private final List<String> problems = new ArrayList<>();
    /** 突き合わせた component と、そのとき判別子つきとして見たか。 */
    private final Map<String, Boolean> checked = new TreeMap<>();

    @Test
    void everyFieldOfTheModelIsDeclaredTheWayTheWireCarriesIt() throws Exception {
        schemas = new ApiTestSupport(context).get("/v3/api-docs").body().path("components").path("schemas");

        // 入口: コントローラが本文に使う型。下書きは behavior の入力そのもの（判別子なし）、
        // 他は behavior の結果のケースとして書かれる（判別子つき）。
        product("Draft", 下書き.class, false);
        product("Submitted", 提出済み.class, true);
        product("Approved", 承認済み.class, true);
        product("Rejected", 却下済み.class, true);
        product("JustificationRequired", 理由が必要.class, true);
        product("NotAuthorized", 権限なし.class, true);
        product("UnknownEmployee", 社員が見つからない.class, true);
        sum("Decision", ReviewDecision.class, Set.of());
        // 保存される申請は提出後だけなので、TravelRequest は 出張申請 から 下書き を除いたもの。
        sum("TravelRequest", 出張申請.class, Set.of(下書き.class));

        Set<String> unchecked = new TreeSet<>();
        schemas.propertyNames().forEach(unchecked::add);
        unchecked.removeAll(checked.keySet());
        for (String name : BOUNDARY_ONLY) {
            if (!unchecked.remove(name)) {
                problems.add(name + ": BOUNDARY_ONLY に挙げたが OpenAPI にない（一覧を直す）");
            }
        }
        unchecked.forEach(name -> problems.add(name + ": どの型とも突き合わせていない component（入口か BOUNDARY_ONLY に足す）"));

        assertThat(problems).as("WireSchemas がモデル・EnglishWire とずれている").isEmpty();
    }

    // ------------------------------------------------------------------------------------------
    // component
    // ------------------------------------------------------------------------------------------

    /** record（積・unit・境界の record）を component と突き合わせる。tagged なら判別子 type を持つはず。 */
    private void product(String name, Class<?> type, boolean tagged) {
        if (!visit(name, tagged)) {
            return;
        }
        JsonNode schema = schemas.path(name);
        if (!"object".equals(schema.path("type").asString())) {
            problems.add(name + ": type が object でない");
            return;
        }
        JsonNode props = schema.path("properties");
        Set<String> required = new TreeSet<>();
        schema.path("required").forEach(r -> required.add(r.asString()));

        Map<String, RecordComponent> expected = new TreeMap<>();
        for (RecordComponent rc : type.getRecordComponents()) {
            String key = EnglishWire.wireKey(rc.getName());
            if (key == null) {
                problems.add(name + "." + rc.getName() + ": EnglishWire にキーの対応がない（ワイヤに日本語のまま出る）");
                key = rc.getName();
            }
            expected.put(key, rc);
        }
        Set<String> expectedKeys = new TreeSet<>(expected.keySet());
        if (tagged) {
            expectedKeys.add(TYPE);
        }
        Set<String> declared = new TreeSet<>();
        props.propertyNames().forEach(declared::add);
        for (String key : expectedKeys) {
            if (!declared.contains(key)) {
                problems.add(name + "." + key + ": モデルにあるが schema にない");
            }
        }
        for (String key : declared) {
            if (!expectedKeys.contains(key)) {
                problems.add(name + "." + key + ": schema にあるがモデルにない");
            }
        }

        if (tagged && props.has(TYPE)) {
            String tag = EnglishWire.wireEnumValue(TYPE, type.getSimpleName());
            if (!props.path(TYPE).path("enum").toString().equals("[\"" + tag + "\"]")) {
                problems.add(name + ".type: enum が [" + tag + "] でない: " + props.path(TYPE).path("enum"));
            }
            if (!required.contains(TYPE)) {
                problems.add(name + ".type: 必須になっていない");
            }
        }
        expected.forEach((key, rc) -> {
            if (!props.has(key)) {
                return;
            }
            boolean optional = rc.getType() == Option.class;
            if (optional == required.contains(key)) {
                problems.add(name + "." + key + ": " + (optional
                        ? "モデルでは省略できる（" + rc.getName() + "?）のに schema で必須"
                        : "モデルでは必須なのに schema で省略できる"));
            }
            value(name + "." + key, props.get(key), rc.getName(), rc.getGenericType());
        });
    }

    /** sealed interface（オブジェクトとして書かれる和）を oneOf + discriminator の component と突き合わせる。 */
    private void sum(String name, Class<?> type, Set<Class<?>> excluded) {
        if (!visit(name, false)) {
            return;
        }
        JsonNode schema = schemas.path(name);
        Map<String, String> expectedMapping = new TreeMap<>();
        Set<String> expectedRefs = new TreeSet<>();
        List<Class<?>> leaves = leaves(type).stream().filter(c -> !excluded.contains(c)).toList();
        for (Class<?> leaf : leaves) {
            String leafName = nameOf(leaf);
            expectedRefs.add(REF + leafName);
            expectedMapping.put(EnglishWire.wireEnumValue(TYPE, leaf.getSimpleName()), REF + leafName);
        }
        Set<String> refs = new TreeSet<>();
        schema.path("oneOf").forEach(o -> refs.add(o.path("$ref").asString()));
        if (!refs.equals(expectedRefs)) {
            problems.add(name + ": oneOf " + refs + " がモデルのケース " + expectedRefs + " と違う");
        }
        if (!TYPE.equals(schema.path("discriminator").path("propertyName").asString())) {
            problems.add(name + ": discriminator の propertyName が type でない");
        }
        Map<String, String> mapping = new TreeMap<>();
        schema.path("discriminator").path("mapping").properties().forEach(e -> mapping.put(e.getKey(), e.getValue().asString()));
        if (!mapping.equals(expectedMapping)) {
            problems.add(name + ": discriminator の mapping " + mapping + " が " + expectedMapping + " と違う");
        }
        for (Class<?> leaf : leaves) {
            product(nameOf(leaf), leaf, true);
        }
    }

    private boolean visit(String name, boolean tagged) {
        if (schemas.path(name).isMissingNode()) {
            problems.add(name + ": component が OpenAPI にない");
            return false;
        }
        Boolean before = checked.putIfAbsent(name, tagged);
        if (before != null && before != tagged) {
            problems.add(name + ": 判別子つきとなしの両方の位置で使われている（component を分ける）");
        }
        return before == null;
    }

    // ------------------------------------------------------------------------------------------
    // フィールドの値
    // ------------------------------------------------------------------------------------------

    private void value(String at, JsonNode schema, String domainKey, Type declared) {
        Type type = declared;
        if (type instanceof ParameterizedType p && p.getRawType() == Option.class) {
            type = p.getActualTypeArguments()[0]; // 省略できるかは呼び出し側で見た。中身の形は同じ
        }
        Class<?> raw = type instanceof ParameterizedType p ? (Class<?>) p.getRawType() : (Class<?>) type;
        if (raw == String.class) {
            scalar(at, schema, "string", null);
        } else if (raw == long.class) {
            scalar(at, schema, "integer", "int64");
        } else if (raw == LocalDate.class) {
            scalar(at, schema, "string", "date");
        } else if (raw == LocalDateTime.class) {
            scalar(at, schema, "string", null); // オフセットなしなので format: date-time（RFC 3339）は付けない
        } else if (isNewtype(raw)) {
            RecordComponent inner = raw.getRecordComponents()[0];
            value(at, schema, domainKey, inner.getGenericType());
            probe(at, schema, raw, inner.getType());
        } else if (raw.isSealed() && leaves(raw).stream().allMatch(c -> c.getRecordComponents().length == 0)) {
            Set<String> expected = new TreeSet<>();
            leaves(raw).forEach(c -> expected.add(EnglishWire.wireEnumValue(domainKey, c.getSimpleName())));
            Set<String> actual = new TreeSet<>();
            schema.path("enum").forEach(v -> actual.add(v.asString()));
            scalar(at, schema, "string", null);
            if (!actual.equals(expected)) {
                problems.add(at + ": enum " + actual + " がモデルのケース " + expected + " と違う");
            }
        } else if (raw.isSealed()) {
            if (ref(at, schema, nameOf(raw))) {
                sum(nameOf(raw), raw, Set.of());
            }
        } else if (raw.isRecord()) {
            if (ref(at, schema, nameOf(raw))) {
                product(nameOf(raw), raw, false);
            }
        } else {
            problems.add(at + ": 検査が扱っていない型 " + type.getTypeName() + "（WireSchemaCoverageTest に足す）");
        }
    }

    private void scalar(String at, JsonNode schema, String type, String format) {
        if (!type.equals(schema.path("type").asString())) {
            problems.add(at + ": type が " + type + " でない: " + schema);
        }
        String actualFormat = schema.has("format") ? schema.get("format").asString() : null;
        if (format == null ? actualFormat != null : !format.equals(actualFormat)) {
            problems.add(at + ": format が " + format + " でない: " + actualFormat);
        }
    }

    private boolean ref(String at, JsonNode schema, String name) {
        String actual = schema.path("$ref").asString();
        if (!(REF + name).equals(actual)) {
            problems.add(at + ": " + REF + name + " を指していない: " + schema);
            return false;
        }
        return true;
    }

    // ------------------------------------------------------------------------------------------
    // newtype の制約: 生成デコーダと schema に同じ値を判定させる
    // ------------------------------------------------------------------------------------------

    /**
     * 空白だけの文字列（" "・タブ・全角空白）は入れない。モデルの 空でない は trim した長さを見るのでデコーダは拒むが、
     * minLength では表せず、pattern で書くと空白の範囲が正規表現の方言（ECMA と Java）で食い違う。
     * schema では description の「空でない」に留め、この検査の対象外とする（既知の穴）。
     */
    private static final List<String> STRING_SAMPLES = List.of("", "a", " a ", "大阪");
    private static final List<Long> INT_SAMPLES = List.of(Long.MIN_VALUE, -1L, 0L, 1L, 100000L, Long.MAX_VALUE);

    private void probe(String at, JsonNode schema, Class<?> newtype, Class<?> inner) {
        Decoder<JsonNode, ?> decoder = jsonDecoder(newtype);
        List<Object> samples = inner == String.class ? List.copyOf(STRING_SAMPLES)
                : inner == long.class ? List.copyOf(INT_SAMPLES) : List.of();
        if (samples.isEmpty()) {
            problems.add(at + ": 制約を試す値がない型 " + inner);
        }
        for (Object sample : samples) {
            JsonNode node = sample instanceof String s
                    ? JsonNodeFactory.instance.stringNode(s)
                    : JsonNodeFactory.instance.numberNode((Long) sample);
            boolean byDecoder = decoder.decode(node) instanceof Ok<?>;
            boolean bySchema = admits(schema, sample);
            if (byDecoder != bySchema) {
                problems.add(at + ": " + node + " を" + (bySchema ? "schema は受け付けるが" : "schema は拒むが")
                        + newtype.getSimpleName() + " のデコーダは" + (byDecoder ? "受け付ける" : "拒む"));
            }
        }
    }

    /** JSON Schema の判定（このリポジトリの schema が使う語だけ）。 */
    private static boolean admits(JsonNode schema, Object sample) {
        if (sample instanceof String s) {
            int length = s.codePointCount(0, s.length());
            return (!schema.has("minLength") || length >= schema.get("minLength").asInt())
                    && (!schema.has("maxLength") || length <= schema.get("maxLength").asInt())
                    && (!schema.has("pattern") || Pattern.compile(schema.get("pattern").asString()).matcher(s).find());
        }
        long n = (Long) sample;
        return (!schema.has("minimum") || n >= schema.get("minimum").asLong())
                && (!schema.has("maximum") || n <= schema.get("maximum").asLong())
                && (!schema.has("exclusiveMinimum") || n > schema.get("exclusiveMinimum").asLong())
                && (!schema.has("exclusiveMaximum") || n < schema.get("exclusiveMaximum").asLong());
    }

    @SuppressWarnings("unchecked")
    private static Decoder<JsonNode, ?> jsonDecoder(Class<?> type) {
        try {
            Method method = type.getMethod("jsonDecoder");
            return (Decoder<JsonNode, ?>) method.invoke(null);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(type + " に jsonDecoder() がない", e);
        }
    }

    // ------------------------------------------------------------------------------------------
    // 型の読み方
    // ------------------------------------------------------------------------------------------

    /** newtype（data X = Y）は value 1 つだけの record として生成される。 */
    private static boolean isNewtype(Class<?> type) {
        RecordComponent[] components = type.getRecordComponents();
        return components != null && components.length == 1 && components[0].getName().equals("value");
    }

    /** 和のケースを葉まで畳む（入れ子の和は sealed interface が sealed interface を許す形で出る）。 */
    private static List<Class<?>> leaves(Class<?> sum) {
        Set<Class<?>> out = new LinkedHashSet<>();
        for (Class<?> c : sum.getPermittedSubclasses()) {
            if (c.isInterface() && c.isSealed()) {
                out.addAll(leaves(c));
            } else {
                out.add(c);
            }
        }
        return List.copyOf(out);
    }

    private final Map<Class<?>, String> names = new HashMap<>(NAMES);

    private String nameOf(Class<?> type) {
        return names.computeIfAbsent(type, t -> {
            String name = EnglishWire.wireEnumValue(TYPE, t.getSimpleName());
            if (name == null) {
                problems.add(t.getName() + ": component 名が決まらない（EnglishWire の type の表か NAMES に足す）");
                return t.getSimpleName();
            }
            return name;
        });
    }
}
