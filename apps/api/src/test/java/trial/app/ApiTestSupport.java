package trial.app;

import java.nio.charset.StandardCharsets;

import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.RequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * アプリに MockMvc で投げる小さな道具。
 *
 * <p>実ポートに HTTP で投げる形にしたかったが、この作業環境では JVM からの TCP 接続が loopback 宛てでも
 * サンドボックスに遮断される（README の「詰まった点」）。MockMvc ならソケットを使わず、
 * メッセージコンバータ（実際のシリアライズ）は通る。
 */
final class ApiTestSupport {

    static final JsonMapper JSON = JsonMapper.builder().build();

    record Response(int status, JsonNode body) {
    }

    private final MockMvc mvc;

    ApiTestSupport(WebApplicationContext context) {
        this.mvc = MockMvcBuilders.webAppContextSetup(context).build();
    }

    Response get(String path) throws Exception {
        return send(MockMvcRequestBuilders.get(path));
    }

    Response post(String path, String json) throws Exception {
        return send(MockMvcRequestBuilders.post(path)
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private Response send(RequestBuilder request) throws Exception {
        var res = mvc.perform(request).andReturn().getResponse();
        String body = res.getContentAsString(StandardCharsets.UTF_8);
        return new Response(res.getStatus(), body.isEmpty() ? JSON.nullNode() : JSON.readTree(body));
    }
}
