package trial.app;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.web.context.WebApplicationContext;

import tools.jackson.databind.SerializationFeature;

/**
 * /v3/api-docs をリポジトリにコミットした apps/api/openapi.json と突き合わせる。
 * apps/web はこのファイルから型を生成するので、コードと食い違ったらここで落とす。
 *
 * <p>更新するときは {@code mvn test -Dopenapi.update=true}（ファイルを書き換えてから比較する）。
 */
@SpringBootTest(properties = "notifier.base-url=")
class OpenApiDocumentTest {

    private static final Path COMMITTED = Path.of("openapi.json");

    @Autowired
    WebApplicationContext context;

    @Test
    void committedOpenApiMatchesTheRunningApp() throws Exception {
        var res = api().get("/v3/api-docs");
        assertThat(res.status()).isEqualTo(200);
        String actual = ApiTestSupport.JSON.writer().with(SerializationFeature.INDENT_OUTPUT)
                .writeValueAsString(res.body()) + "\n";
        if (Boolean.getBoolean("openapi.update")) {
            Files.writeString(COMMITTED, actual, StandardCharsets.UTF_8);
        }
        assertThat(Files.exists(COMMITTED))
                .as("apps/api/openapi.json がない。mvn test -Dopenapi.update=true で作る").isTrue();
        assertThat(Files.readString(COMMITTED, StandardCharsets.UTF_8))
                .as("openapi.json がコードと食い違っている。mvn test -Dopenapi.update=true で更新し、apps/web で pnpm gen:api を実行する")
                .isEqualTo(actual);
    }

    private ApiTestSupport api() {
        return new ApiTestSupport(context);
    }
}
