package trial.app;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withAccepted;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import tools.jackson.databind.JsonNode;
import trial.出張.提出済み;

/**
 * api → notifier の本文の形を確かめる。notifier（Go）は未知のキーを拒否するので、ここで送るキーは
 * services/notifier/main.go の ApprovalRequest と一致していなければならない。
 * （この作業環境では JVM からの TCP が遮断されるので、実通信の代わりに MockRestServiceServer で見る。）
 */
class ApprovalRequestNotifierTest {

    private static 提出済み submitted(String route) {
        JsonNode wire = ApiTestSupport.JSON.readTree("""
                {"applicant":"e-001","destination":"福岡","purpose":"顧客訪問","period":{"startsOn":"2027-01-12","endsOn":"2027-01-13"},
                 "estimatedCost":150000,"submittedAt":"2027-01-05T09:00:00","route":%s}""".formatted(route));
        return switch (提出済み.jsonDecoder().decode(EnglishWire.toDomain(wire))) {
            case net.unit8.raoh.Ok<提出済み> ok -> ok.value();
            case net.unit8.raoh.Err<提出済み> err -> throw new AssertionError(err.issues().flatten());
        };
    }

    @Test
    void sendsTheEnglishApprovalRequestTheNotifierAccepts() {
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var notifier = new ApprovalRequestNotifier("http://notifier.test", builder);
        server.expect(requestTo("http://notifier.test/approval-requests"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().json("""
                        {"requestId":"TR-0002","applicant":"e-001","route":"ExecutiveApproval","estimatedCost":150000}""", true))
                .andRespond(withAccepted());

        notifier.approvalRequested("TR-0002", submitted("{\"type\":\"ExecutiveApproval\",\"justification\":\"役員同席が必要\"}"));
        server.verify();
    }

    @Test
    void notifierFailureDoesNotFailTheSubmission() {
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var notifier = new ApprovalRequestNotifier("http://notifier.test", builder);
        server.expect(requestTo("http://notifier.test/approval-requests")).andRespond(withServerError());

        assertThatCode(() -> notifier.approvalRequested("TR-0001", submitted("{\"type\":\"ManagerApproval\"}")))
                .doesNotThrowAnyException();
    }
}
