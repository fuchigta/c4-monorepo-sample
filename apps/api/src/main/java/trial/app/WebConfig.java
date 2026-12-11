package trial.app;

import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.servers.Server;

@Configuration
class WebConfig implements WebMvcConfigurer {

    private final String[] allowedOrigins;

    WebConfig(@Value("${app.cors.allowed-origins:}") String[] allowedOrigins) {
        this.allowedOrigins = allowedOrigins;
    }

    /** 本番配置（Cloudflare Pages → OCI VM）では別オリジンになるので、許可するオリジンだけを設定で渡す。 */
    @Override
    public void addCorsMappings(CorsRegistry registry) {
        if (allowedOrigins.length > 0) {
            registry.addMapping("/travel-requests/**").allowedOrigins(allowedOrigins).allowedMethods("GET", "POST");
        }
    }

    @Bean
    OpenAPI travelApiInfo() {
        return new OpenAPI().info(new Info()
                .title("出張申請 API")
                .version("0.1.0")
                .description("ワイヤ形式は英語キー（souther-trial の EnglishWire）。モデルは apps/api/src/main/souther/travel.sou。"
                        + " 仕様: docs/wiki/api-spec.md"))
                // 起動ポートが servers に入ると openapi.json が毎回変わるので、相対の "/" に固定する。
                .servers(List.of(new Server().url("/")));
    }
}
