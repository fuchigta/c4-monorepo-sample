package trial.app;

import java.time.Clock;
import java.time.ZoneId;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

import trial.出張.ルートを決める;
import trial.出張.却下する;
import trial.出張.承認する;
import trial.出張.提出する;
import trial.出張.現在時刻;
import trial.出張.社員を引く;

@SpringBootApplication
public class TravelApplication {

    public static void main(String[] args) {
        SpringApplication.run(TravelApplication.class, args);
    }

    @Bean
    Clock clock() {
        return Clock.system(ZoneId.of("Asia/Tokyo"));
    }

    // 依存のない behavior は of()、注入が要る behavior は bind(...) で組み立てる。
    // bind の引数は Souther 側の `depends on` の並びそのもの。

    @Bean
    ルートを決める ルートを決める() {
        return ルートを決める.of();
    }

    @Bean
    提出する 提出する(現在時刻 現在時刻) {
        return 提出する.bind(現在時刻);
    }

    @Bean
    承認する 承認する(現在時刻 現在時刻, 社員を引く 社員を引く) {
        return 承認する.bind(現在時刻, 社員を引く);
    }

    @Bean
    却下する 却下する(現在時刻 現在時刻, 社員を引く 社員を引く) {
        return 却下する.bind(現在時刻, 社員を引く);
    }
}
