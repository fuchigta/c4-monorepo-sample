package trial.app.wire;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.NOT_REQUIRED;
import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

import java.util.List;
import java.util.Map;

import io.swagger.v3.oas.annotations.media.DiscriminatorMapping;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * OpenAPI に載せるための、英語ワイヤ形式の「形だけ」の型。実行時には使わない。
 *
 * <p>実際の入出力は Souther の生成デコーダ／エンコーダと {@code EnglishWire} が行い、コントローラは
 * {@code JsonNode} を受けて {@code Object} を返す。そのままでは springdoc が形を推論できないので、
 * ワイヤの形をここに写してコントローラの注釈から参照する。
 *
 * <p>注意（サンプルとしての割り切り）: ここはモデル（travel.sou）と EnglishWire の手写しで、ずれても
 * コンパイルは落ちない。Souther 0.5 には schema を出す仕組みがないので、ずれはテストで落とす:
 * {@code WireSchemaCoverageTest} が Souther の生成型（record／sealed interface）をリフレクションで辿り、
 * モデルから来る component の全フィールド（キー・必須・型・ケース・判別子）と newtype の制約
 * （生成デコーダに境界の値を投げて minLength・minimum と比べる）を突き合わせる。
 * 手で書いたまま残るのは説明・例と、モデルにない境界の形（ReviewBody・Issue・InvalidInput・保存つきの形）。
 * 後者は {@code WireContractTest} が代表ケースの応答で見る。
 */
public final class WireSchemas {

    private WireSchemas() {
    }

    private static final String DATE_TIME_EXAMPLE = "2027-01-05T09:00:00";

    // ---------------------------------------------------------------------------------------------
    // 値
    // ---------------------------------------------------------------------------------------------

    @Schema(name = "Period", description = "出張期間。endsOn は startsOn より前にならない（不変条件 逆転しない）。")
    public record Period(
            @Schema(requiredMode = REQUIRED, format = "date", example = "2027-01-12") String startsOn,
            @Schema(requiredMode = REQUIRED, format = "date", example = "2027-01-13") String endsOn) {
    }

    @Schema(name = "Route", description = "承認ルート。提出時に金額と理由で決まる。",
            oneOf = {ManagerApproval.class, ExecutiveApproval.class},
            discriminatorProperty = "type",
            discriminatorMapping = {
                    @DiscriminatorMapping(value = "ManagerApproval", schema = ManagerApproval.class),
                    @DiscriminatorMapping(value = "ExecutiveApproval", schema = ExecutiveApproval.class)})
    public interface Route {
    }

    @Schema(name = "ManagerApproval", description = "部長承認（予定費用が上限 100,000 円以下）。")
    public record ManagerApproval(
            @Schema(requiredMode = REQUIRED, allowableValues = "ManagerApproval") String type) {
    }

    @Schema(name = "ExecutiveApproval", description = "役員承認（上限超え）。申請者の理由を運ぶ。")
    public record ExecutiveApproval(
            @Schema(requiredMode = REQUIRED, allowableValues = "ExecutiveApproval") String type,
            @Schema(requiredMode = REQUIRED, minLength = 1) String justification) {
    }

    // ---------------------------------------------------------------------------------------------
    // 申請の状態
    // ---------------------------------------------------------------------------------------------

    @Schema(name = "Draft", description = "下書き（提出の入力）。上限超えなら justification が必要。")
    public record Draft(
            @Schema(requiredMode = REQUIRED, minLength = 1, example = "e-001") String applicant,
            @Schema(requiredMode = REQUIRED, minLength = 1, example = "大阪") String destination,
            @Schema(requiredMode = REQUIRED, minLength = 1, example = "顧客訪問") String purpose,
            @Schema(requiredMode = REQUIRED) Period period,
            @Schema(requiredMode = REQUIRED, minimum = "0", example = "50000") long estimatedCost,
            @Schema(requiredMode = NOT_REQUIRED, minLength = 1) String justification) {
    }

    @Schema(name = "TravelRequest", description = "提出後の出張申請（Submitted → Approved / Rejected）。",
            oneOf = {Submitted.class, Approved.class, Rejected.class},
            discriminatorProperty = "type",
            discriminatorMapping = {
                    @DiscriminatorMapping(value = "Submitted", schema = Submitted.class),
                    @DiscriminatorMapping(value = "Approved", schema = Approved.class),
                    @DiscriminatorMapping(value = "Rejected", schema = Rejected.class)})
    public interface TravelRequest {
    }

    @Schema(name = "Submitted", description = "提出済み。")
    public record Submitted(
            @Schema(requiredMode = REQUIRED, allowableValues = "Submitted") String type,
            @Schema(requiredMode = REQUIRED, minLength = 1) String applicant,
            @Schema(requiredMode = REQUIRED, minLength = 1) String destination,
            @Schema(requiredMode = REQUIRED, minLength = 1) String purpose,
            @Schema(requiredMode = REQUIRED) Period period,
            @Schema(requiredMode = REQUIRED, minimum = "0") long estimatedCost,
            @Schema(requiredMode = REQUIRED, example = DATE_TIME_EXAMPLE, description = "ローカル日時（オフセットなし、秒まで）") String submittedAt,
            @Schema(requiredMode = REQUIRED) Route route) {
    }

    @Schema(name = "Approved", description = "承認済み（提出済み + 承認日時・承認者）。")
    public record Approved(
            @Schema(requiredMode = REQUIRED, allowableValues = "Approved") String type,
            @Schema(requiredMode = REQUIRED, minLength = 1) String applicant,
            @Schema(requiredMode = REQUIRED, minLength = 1) String destination,
            @Schema(requiredMode = REQUIRED, minLength = 1) String purpose,
            @Schema(requiredMode = REQUIRED) Period period,
            @Schema(requiredMode = REQUIRED, minimum = "0") long estimatedCost,
            @Schema(requiredMode = REQUIRED, example = DATE_TIME_EXAMPLE) String submittedAt,
            @Schema(requiredMode = REQUIRED) Route route,
            @Schema(requiredMode = REQUIRED, example = DATE_TIME_EXAMPLE) String approvedAt,
            @Schema(requiredMode = REQUIRED, minLength = 1) String approvedBy) {
    }

    @Schema(name = "Rejected", description = "却下済み（提出済み + 却下日時・却下者・コメント）。")
    public record Rejected(
            @Schema(requiredMode = REQUIRED, allowableValues = "Rejected") String type,
            @Schema(requiredMode = REQUIRED, minLength = 1) String applicant,
            @Schema(requiredMode = REQUIRED, minLength = 1) String destination,
            @Schema(requiredMode = REQUIRED, minLength = 1) String purpose,
            @Schema(requiredMode = REQUIRED) Period period,
            @Schema(requiredMode = REQUIRED, minimum = "0") long estimatedCost,
            @Schema(requiredMode = REQUIRED, example = DATE_TIME_EXAMPLE) String submittedAt,
            @Schema(requiredMode = REQUIRED) Route route,
            @Schema(requiredMode = REQUIRED, example = DATE_TIME_EXAMPLE) String rejectedAt,
            @Schema(requiredMode = REQUIRED, minLength = 1) String rejectedBy,
            @Schema(requiredMode = REQUIRED, minLength = 1) String comment) {
    }

    // ---------------------------------------------------------------------------------------------
    // 審査の入力
    // ---------------------------------------------------------------------------------------------

    @Schema(name = "Decision", description = "審査の判断。モデルの型ではなく、承認する／却下するへ振り分けるための境界の形。",
            oneOf = {Approve.class, Reject.class},
            discriminatorProperty = "type",
            discriminatorMapping = {
                    @DiscriminatorMapping(value = "Approve", schema = Approve.class),
                    @DiscriminatorMapping(value = "Reject", schema = Reject.class)})
    public interface Decision {
    }

    @Schema(name = "Approve")
    public record Approve(
            @Schema(requiredMode = REQUIRED, allowableValues = "Approve") String type,
            @Schema(requiredMode = REQUIRED, minLength = 1, example = "m-001") String reviewer) {
    }

    @Schema(name = "Reject")
    public record Reject(
            @Schema(requiredMode = REQUIRED, allowableValues = "Reject") String type,
            @Schema(requiredMode = REQUIRED, minLength = 1, example = "m-001") String reviewer,
            @Schema(requiredMode = REQUIRED, minLength = 1) String comment) {
    }

    @Schema(name = "ReviewBody", description = "stateless な /review の本文。")
    public record ReviewBody(
            @Schema(requiredMode = REQUIRED) Submitted request,
            @Schema(requiredMode = REQUIRED) Decision decision) {
    }

    // ---------------------------------------------------------------------------------------------
    // 業務上の「だめ」（結果のケース）とエラー
    // ---------------------------------------------------------------------------------------------

    @Schema(name = "JustificationRequired", description = "上限超えで理由がない提出（422）。")
    public record JustificationRequired(
            @Schema(requiredMode = REQUIRED, allowableValues = "JustificationRequired") String type,
            @Schema(requiredMode = REQUIRED, minimum = "0", example = "100000") long limit,
            @Schema(requiredMode = REQUIRED, minimum = "0") long estimatedCost) {
    }

    @Schema(name = "NotAuthorized", description = "本人審査または職位不足（403）。")
    public record NotAuthorized(
            @Schema(requiredMode = REQUIRED, allowableValues = "NotAuthorized") String type) {
    }

    @Schema(name = "UnknownEmployee", description = "審査者が社員台帳にいない（422）。")
    public record UnknownEmployee(
            @Schema(requiredMode = REQUIRED, allowableValues = "UnknownEmployee") String type) {
    }

    @Schema(name = "Issue", description = "入力検証のエラー 1 件。path は JSON Pointer（英語キー）。")
    public record Issue(
            @Schema(requiredMode = REQUIRED, example = "/estimatedCost") String path,
            @Schema(requiredMode = REQUIRED, example = "out_of_range") String code,
            @Schema(requiredMode = REQUIRED) String message,
            @Schema(requiredMode = NOT_REQUIRED) Map<String, Object> meta) {
    }

    @Schema(name = "InvalidInput", description = "入力が型に合わない（400）。エラーはまとめて返る。")
    public record InvalidInput(
            @Schema(requiredMode = REQUIRED, allowableValues = "InvalidInput") String type,
            @Schema(requiredMode = REQUIRED) List<Issue> issues) {
    }

    // ---------------------------------------------------------------------------------------------
    // 保存つきエンドポイント（このモノレポで追加）
    // ---------------------------------------------------------------------------------------------

    @Schema(name = "StoredTravelRequest", description = "保存された申請。request の形は souther-trial のワイヤ形式そのまま。")
    public record StoredTravelRequest(
            @Schema(requiredMode = REQUIRED, example = "TR-0001") String id,
            @Schema(requiredMode = REQUIRED) TravelRequest request) {
    }

    @Schema(name = "NotFound")
    public record NotFound(
            @Schema(requiredMode = REQUIRED, allowableValues = "NotFound") String type,
            @Schema(requiredMode = REQUIRED) String id) {
    }

    @Schema(name = "AlreadyReviewed", description = "審査済みの申請をもう一度審査しようとした（409）。")
    public record AlreadyReviewed(
            @Schema(requiredMode = REQUIRED, allowableValues = "AlreadyReviewed") String type,
            @Schema(requiredMode = REQUIRED) StoredTravelRequest current) {
    }
}
