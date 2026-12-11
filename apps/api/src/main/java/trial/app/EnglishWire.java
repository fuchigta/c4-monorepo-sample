package trial.app;

import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.unit8.raoh.Issue;
import net.unit8.raoh.Issues;
import net.unit8.raoh.Path;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ObjectNode;

/**
 * REST 境界の英語ワイヤ形式と、Souther モデルの日本語語彙との対応表。対応表はこのクラスにだけ置く。
 *
 * <p>モデル（src/main/souther）の語彙は日本語のまま変えず、キー名のカスタムは境界（Java）の仕事として
 * ここに閉じ込める。変換するのは次の 2 種類だけ。
 * <ul>
 *   <li>オブジェクトのキー（{@link #KEYS}）。</li>
 *   <li>列挙が文字列として現れる位置の値（{@link #ENUM_POSITIONS}）。位置は「どのキーの値か」で決める：
 *       {@code 職位} の値と、判別子 {@code type} の値。それ以外の位置の文字列
 *       （氏名・行き先・目的・理由・却下コメントなどの自由文、ID、日付）は、列挙値と同じ文字列でも触らない。</li>
 * </ul>
 * 対応は全単射で、逆向きの表は起動時に組み立てる（重複があれば起動時に落ちる）。
 *
 * <p>{@code 承認ルート} は理由を運ぶケース（{@code 役員承認 { 理由 }}）を持つ直和なので、生成エンコーダは
 * 列挙の文字列ではなく判別子つきのオブジェクトを書く（部長承認も {@code {"type":"部長承認"}} になる）。
 * ワイヤもモデルと同じ形にそろえ、どちらのケースも判別子つきのオブジェクト（{@code {"type":"ManagerApproval"}}、
 * {@code {"type":"ExecutiveApproval","justification":…}}）で読み書きする。ケース名は判別子 {@code type} の表で
 * 訳すので、{@code 承認ルート} の位置に特別な扱いはない。文字列の {@code "ManagerApproval"} は受け付けない
 * （生成デコーダがオブジェクトでない値として弾く）。
 */
final class EnglishWire {

    private EnglishWire() {
    }

    /** オブジェクトのキー（日本語 → 英語）。レコードのフィールド名と、/review の引数キー。 */
    private static final Map<String, String> KEYS = ordered(
            // 申請共通
            "申請者", "applicant",
            "行き先", "destination",
            "目的", "purpose",
            "出張期間", "period",
            "予定費用", "estimatedCost",
            // 下書きの入力と、役員承認のルートが運ぶ理由
            "理由", "justification",
            // 出張期間
            "出発日", "startsOn",
            "帰着日", "endsOn",
            // 提出で足される項目（提出済み・承認済み・却下済み）と、承認・却下で足される項目
            "提出日時", "submittedAt",
            "承認ルート", "route",
            "承認日時", "approvedAt",
            "承認者", "approvedBy",
            "却下日時", "rejectedAt",
            "却下者", "rejectedBy",
            "却下コメント", "comment",
            // 理由が必要
            "上限", "limit",
            // /review の decision の審査者（モデルの型ではなく、コントローラが振り分けに使うキー）
            "審査者", "reviewer",
            // 社員（ワイヤには出ないが、モデルのフィールドなので揃えておく）
            "社員ID", "id",
            "氏名", "name",
            "職位", "grade",
            // /review の本文（request と decision）
            "申請", "request",
            "判断", "decision");

    /** 判別子のキー。生成エンコーダ／デコーダが使う名前で、日英で同じ。 */
    private static final String TYPE = "type";

    /** 列挙が現れる位置（日本語のキー）ごとの値の対応（日本語 → 英語）。 */
    private static final Map<String, Map<String, String>> ENUM_POSITIONS = Map.of(
            "職位", ordered(
                    "一般職", "Staff",
                    "部長", "Manager",
                    "役員", "Executive"),
            TYPE, ordered(
                    // 出張申請のケース
                    "下書き", "Draft",
                    "提出済み", "Submitted",
                    "承認済み", "Approved",
                    "却下済み", "Rejected",
                    // behavior の結果のケース
                    "理由が必要", "JustificationRequired",
                    "権限なし", "NotAuthorized",
                    "社員が見つからない", "UnknownEmployee",
                    // 承認ルートのケース
                    "部長承認", "ManagerApproval",
                    "役員承認", "ExecutiveApproval",
                    // /review の decision のケース（入力側。コントローラが 承認する／却下する へ振り分ける）
                    "承認", "Approve",
                    "却下", "Reject"));

    private static final Map<String, String> KEYS_TO_DOMAIN = inverse(KEYS);
    private static final Map<String, Map<String, String>> ENUM_POSITIONS_TO_DOMAIN = new HashMap<>();

    static {
        ENUM_POSITIONS.forEach((key, values) -> ENUM_POSITIONS_TO_DOMAIN.put(key, inverse(values)));
    }

    // ------------------------------------------------------------------------------------------
    // リクエスト: 英語 → 日本語
    // ------------------------------------------------------------------------------------------

    /**
     * 受け取った JSON のキーと列挙値を日本語に差し替える（新しいツリーを返す）。
     * 英語ワイヤに無い名前は英語版で未知の名前を送ったのと同じ扱いにするため、日本語の名前を直接送ってきても
     * 素通しにはしない（{@link #foreign}）。
     */
    static JsonNode toDomain(JsonNode node) {
        return toDomain(node, null);
    }

    private static JsonNode toDomain(JsonNode node, String domainKey) {
        if (node.isObject()) {
            ObjectNode out = JsonNodeFactory.instance.objectNode();
            for (Map.Entry<String, JsonNode> e : node.properties()) {
                String key = domainName(KEYS_TO_DOMAIN, KEYS, e.getKey());
                out.set(key, toDomain(e.getValue(), key));
            }
            return out;
        }
        if (node.isArray()) {
            ArrayNode out = JsonNodeFactory.instance.arrayNode();
            node.values().forEach(v -> out.add(toDomain(v, domainKey)));
            return out;
        }
        Map<String, String> enumValues = ENUM_POSITIONS_TO_DOMAIN.get(domainKey);
        if (enumValues != null && node.isString()) {
            return JsonNodeFactory.instance.stringNode(
                    domainName(enumValues, ENUM_POSITIONS.get(domainKey), node.asString()));
        }
        return node;
    }

    private static String domainName(Map<String, String> toDomain, Map<String, String> toWire, String name) {
        String domain = toDomain.get(name);
        if (domain != null) {
            return domain;
        }
        return toWire.containsKey(name) ? foreign(name) : name;
    }

    /**
     * 日本語の名前がそのまま英語ワイヤに来たときの置き換え。英語版にとっては未知の名前なので、
     * 生成デコーダが未知のキー・未知のケースとして扱う名前にずらす（キーなら無視されて必須欠落、
     * 列挙値なら not_allowed になり、英語版と同じ結果になる）。
     */
    private static String foreign(String name) {
        return FOREIGN_PREFIX + name;
    }

    private static final String FOREIGN_PREFIX = "?";

    // ------------------------------------------------------------------------------------------
    // レスポンス: 日本語 → 英語
    // ------------------------------------------------------------------------------------------

    /** 生成エンコーダの出力ツリー（Map / List / 値）のキーと列挙値を英語に差し替える。 */
    static Object toWire(Object encoded) {
        return toWire(encoded, null);
    }

    private static Object toWire(Object value, String domainKey) {
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> out = new LinkedHashMap<>();
            map.forEach((k, v) -> {
                String key = String.valueOf(k);
                out.put(KEYS.getOrDefault(key, key), toWire(v, key));
            });
            return out;
        }
        if (value instanceof Collection<?> list) {
            return list.stream().map(v -> toWire(v, domainKey)).toList();
        }
        Map<String, String> enumValues = ENUM_POSITIONS.get(domainKey);
        if (enumValues != null && value instanceof String s) {
            return enumValues.getOrDefault(s, s);
        }
        return value;
    }

    /**
     * Raoh の issue を英語ワイヤに合わせる。パスの各セグメントをキー表で英語にし、
     * not_allowed の許容値（列挙の位置）も英語にする。invariant 違反の meta（型名・節名）はモデルの識別子なので
     * 変換しない。
     */
    static List<Map<String, Object>> issuesToWire(Issues issues) {
        Issues translated = new Issues(issues.asList().stream().map(EnglishWire::issueToWire).toList());
        return translated.toJsonList();
    }

    private static Issue issueToWire(Issue issue) {
        List<String> segments = issue.path().segments();
        Path path = Path.ROOT;
        for (String segment : segments) {
            path = path.append(KEYS.getOrDefault(segment, segment));
        }
        String message = issue.message();
        Map<String, Object> meta = issue.meta();
        Map<String, String> enumValues = segments.isEmpty() ? null : ENUM_POSITIONS.get(segments.getLast());
        if (enumValues != null && meta != null && meta.get("allowed") instanceof Collection<?> allowed) {
            List<String> wireAllowed = allowed.stream()
                    .map(String::valueOf)
                    .map(v -> enumValues.getOrDefault(v, v))
                    .sorted()
                    .toList();
            Map<String, Object> wireMeta = new LinkedHashMap<>(meta);
            wireMeta.put("allowed", wireAllowed);
            // 文字列の列挙は受け取った値を actual に載せる。送られてきたままの値に戻す（foreign のずらしを見せない）。
            if (meta.get("actual") instanceof String actual && actual.startsWith(FOREIGN_PREFIX)) {
                wireMeta.put("actual", actual.substring(FOREIGN_PREFIX.length()));
            }
            meta = wireMeta;
            // Raoh の既定文言は許容値を並べたもの。その形のときだけ英語の並びで作り直す。
            if (("must be one of " + allowed).equals(message)) {
                message = "must be one of " + wireAllowed;
            }
        }
        return new Issue(path, issue.code(), issue.messageKey(), message, meta, issue.customMessage());
    }

    // ------------------------------------------------------------------------------------------
    // 対応表の参照（WireSchemaCoverageTest がモデルの形を英語ワイヤに写すのに使う）
    // ------------------------------------------------------------------------------------------

    /** 日本語のキーの英語名。対応がなければ {@code null}（そのキーはワイヤに日本語のまま出る）。 */
    static String wireKey(String domainKey) {
        return KEYS.get(domainKey);
    }

    /**
     * 列挙が現れる位置（日本語のキー、判別子なら {@code "type"}）での値の英語名。
     * 対応がなければ {@code null}。
     */
    static String wireEnumValue(String domainKey, String domainValue) {
        Map<String, String> values = ENUM_POSITIONS.get(domainKey);
        return values == null ? null : values.get(domainValue);
    }

    // ------------------------------------------------------------------------------------------

    private static Map<String, String> ordered(String... pairs) {
        Map<String, String> map = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            if (map.put(pairs[i], pairs[i + 1]) != null) {
                throw new IllegalStateException("対応表のキーが重複: " + pairs[i]);
            }
        }
        return Map.copyOf(map);
    }

    private static Map<String, String> inverse(Map<String, String> map) {
        Map<String, String> inverse = new HashMap<>();
        map.forEach((domain, wire) -> {
            if (inverse.put(wire, domain) != null) {
                throw new IllegalStateException("対応表の英語名が重複: " + wire);
            }
        });
        return Map.copyOf(inverse);
    }
}
