package trial.app;

import java.time.Duration;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import trial.出張.提出済み;

/**
 * 通知サービス（services/notifier、Go）へ「承認依頼」を送る。
 *
 * <p>通知は best-effort: 送れなくても提出は成立させ、警告ログだけ残す（申請の正本は api 側にあり、
 * 通知は再送できる副作用という位置づけ。docs/wiki/notification-spec.md）。
 * {@code notifier.base-url} が空なら何もしない。
 */
@Component
class ApprovalRequestNotifier {

    private static final Logger log = LoggerFactory.getLogger(ApprovalRequestNotifier.class);

    private final RestClient client;
    private final boolean enabled;

    ApprovalRequestNotifier(@Value("${notifier.base-url:}") String baseUrl) {
        this.enabled = !baseUrl.isBlank();
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(2));
        factory.setReadTimeout(Duration.ofSeconds(2));
        this.client = RestClient.builder().baseUrl(enabled ? baseUrl : "http://disabled.invalid").requestFactory(factory).build();
    }

    void approvalRequested(String id, 提出済み 申請) {
        if (!enabled) {
            return;
        }
        // 通知のワイヤも英語。ルートのケース名などの対応表は EnglishWire にだけ置くので、提出済みを一度
        // 英語ワイヤにしてから必要な項目を拾う（ここで日英の対応を重ねて書かない）。
        Map<?, ?> wire = (Map<?, ?>) EnglishWire.toWire(提出済み.encoder().encode(申請));
        var body = Map.of(
                "requestId", id,
                "applicant", wire.get("applicant"),
                "route", ((Map<?, ?>) wire.get("route")).get("type"),
                "estimatedCost", wire.get("estimatedCost"));
        try {
            client.post().uri("/approval-requests").contentType(MediaType.APPLICATION_JSON).body(body)
                    .retrieve().toBodilessEntity();
        } catch (RuntimeException e) {
            // RestClientException だけでなく、壊れた応答（ステータス行が HTTP でない等）は IllegalArgumentException で
            // 来る。どれも提出の成否には影響させない。
            log.warn("承認依頼の通知に失敗（提出は成立済み）: id={} cause={}", id, e.getMessage());
        }
    }
}
