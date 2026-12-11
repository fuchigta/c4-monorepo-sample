package trial.app;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.web.context.WebApplicationContext;

import tools.jackson.databind.JsonNode;

/**
 * 代表ケースを実際に投げ、応答が OpenAPI に宣言した schema に収まるかを確かめる。
 * モデルから来る形は {@link WireSchemaCoverageTest} が全フィールドで見るので、ここが受け持つのは実際の応答と、
 * モデルにない境界の形（保存つきの StoredTravelRequest・AlreadyReviewed・NotFound、InvalidInput）
 * （完全な JSON Schema 検証ではなく、キーの過不足・判別子 type の値・入れ子のオブジェクトだけを見る簡易版）。
 */
@SpringBootTest(properties = "notifier.base-url=")
class WireContractTest {

    private static final String DRAFT = """
            {"applicant":"e-001","destination":"大阪","purpose":"顧客訪問","period":{"startsOn":"2027-01-12","endsOn":"2027-01-13"},"estimatedCost":%d%s}""";

    @Autowired
    WebApplicationContext context;

    JsonNode openApi;

    @BeforeEach
    void loadOpenApi() throws Exception {
        openApi = api().get("/v3/api-docs").body();
    }

    @Test
    void storedWorkflowFollowsTheDeclaredSchemas() throws Exception {
        // 提出（部長承認）→ 承認
        var created = call("POST", "/travel-requests", DRAFT.formatted(50000, ""), 201);
        String id = created.path("id").asString();
        assertThat(created.at("/request/route/type").asString()).isEqualTo("ManagerApproval");
        call("GET", "/travel-requests/" + id, null, 200);
        call("POST", "/travel-requests/" + id + "/review", "{\"type\":\"Approve\",\"reviewer\":\"m-001\"}", 200);
        var again = call("POST", "/travel-requests/" + id + "/review", "{\"type\":\"Approve\",\"reviewer\":\"m-001\"}", 409);
        assertThat(again.at("/current/request/type").asString()).isEqualTo("Approved");

        // 提出（役員承認）→ 部長は権限なし → 役員が却下
        var exec = call("POST", "/travel-requests", DRAFT.formatted(150000, ",\"justification\":\"役員同席が必要\""), 201);
        String execId = exec.path("id").asString();
        assertThat(exec.at("/request/route/justification").asString()).isEqualTo("役員同席が必要");
        call("POST", "/travel-requests/" + execId + "/review", "{\"type\":\"Approve\",\"reviewer\":\"m-001\"}", 403);
        call("POST", "/travel-requests/" + execId + "/review", "{\"type\":\"Approve\",\"reviewer\":\"z-999\"}", 422);
        call("POST", "/travel-requests/" + execId + "/review", "{\"type\":\"Reject\",\"reviewer\":\"x-001\",\"comment\":\"今期は見送り\"}", 200);

        // 業務上の「だめ」と入力エラー
        call("POST", "/travel-requests", DRAFT.formatted(100001, ""), 422);
        call("POST", "/travel-requests", DRAFT.formatted(-1, ""), 400);
        call("POST", "/travel-requests/TR-9999/review", "{\"type\":\"Approve\",\"reviewer\":\"m-001\"}", 404);

        var list = call("GET", "/travel-requests", null, 200);
        assertThat(list.size()).isEqualTo(2);
    }

    @Test
    void statelessEndpointsKeepTheSoutherTrialWireFormat() throws Exception {
        var submitted = call("POST", "/travel-requests/submit", DRAFT.formatted(100001, ",\"justification\":\"役員同席が必要\""), 200);
        assertThat(submitted.path("route").toString())
                .isEqualTo("{\"justification\":\"役員同席が必要\",\"type\":\"ExecutiveApproval\"}");
        String review = "{\"request\":" + submitted + ",\"decision\":{\"type\":\"Approve\",\"reviewer\":\"x-001\"}}";
        var approved = call("POST", "/travel-requests/review", review, 200);
        assertThat(approved.path("approvedBy").asString()).isEqualTo("x-001");
    }

    /** 投げて、ステータスを確かめ、そのステータスに宣言した schema と応答を突き合わせる。 */
    private JsonNode call(String method, String path, String body, int expectedStatus) throws Exception {
        var res = method.equals("GET") ? api().get(path) : api().post(path, body);
        assertThat(res.status()).as("%s %s → %s", method, path, res.body()).isEqualTo(expectedStatus);
        JsonNode schema = declaredSchema(method, path, expectedStatus);
        List<String> problems = new ArrayList<>();
        check(res.body(), schema, "", problems);
        assertThat(problems).as("%s %s の応答 %s が schema と合わない", method, path, res.body()).isEmpty();
        return res.body();
    }

    private JsonNode declaredSchema(String method, String path, int status) {
        String template = path.replaceAll("^/travel-requests/(TR-\\d+)(/review)?$", "/travel-requests/{id}$2");
        JsonNode op = openApi.path("paths").path(template).path(method.toLowerCase());
        JsonNode schema = op.path("responses").path(String.valueOf(status)).path("content").path("*/*").path("schema");
        if (schema.isMissingNode()) {
            schema = op.path("responses").path(String.valueOf(status)).path("content").path("application/json").path("schema");
        }
        assertThat(schema.isMissingNode()).as("%s %s %d の schema が OpenAPI にない", method, template, status).isFalse();
        return schema;
    }

    private JsonNode resolve(JsonNode schema) {
        while (schema.has("$ref")) {
            String name = schema.get("$ref").asString().replace("#/components/schemas/", "");
            schema = openApi.path("components").path("schemas").path(name);
        }
        return schema;
    }

    private void check(JsonNode value, JsonNode schema, String at, List<String> problems) {
        schema = resolve(schema);
        if (schema.has("oneOf")) {
            List<String> candidateProblems = null;
            for (JsonNode candidate : schema.get("oneOf")) {
                List<String> p = new ArrayList<>();
                check(value, candidate, at, p);
                if (p.isEmpty()) {
                    return;
                }
                candidateProblems = p;
            }
            problems.add(at + ": oneOf のどれにも合わない（最後の候補: " + candidateProblems + "）");
            return;
        }
        if ("array".equals(schema.path("type").asString())) {
            for (int i = 0; i < value.size(); i++) {
                check(value.get(i), schema.path("items"), at + "/" + i, problems);
            }
            return;
        }
        if (schema.has("enum") && !schema.get("enum").toString().contains("\"" + value.asString() + "\"")) {
            problems.add(at + ": " + value + " は " + schema.get("enum") + " にない");
            return;
        }
        JsonNode props = schema.path("properties");
        if (!"object".equals(schema.path("type").asString()) || props.isMissingNode()) {
            return; // 値（文字列・数値）や meta のような自由な object は見ない
        }
        if (!value.isObject()) {
            problems.add(at + ": object ではない");
            return;
        }
        for (String key : value.propertyNames()) {
            if (!props.has(key)) {
                problems.add(at + "/" + key + ": schema にないキー");
            } else {
                check(value.get(key), props.get(key), at + "/" + key, problems);
            }
        }
        for (JsonNode required : schema.path("required")) {
            if (!value.has(required.asString())) {
                problems.add(at + "/" + required.asString() + ": 必須キーがない");
            }
        }
    }

    private ApiTestSupport api() {
        return new ApiTestSupport(context);
    }
}
