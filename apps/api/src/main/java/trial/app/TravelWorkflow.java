package trial.app;

import java.util.Map;
import java.util.Optional;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import net.unit8.raoh.Err;
import net.unit8.raoh.Issues;
import net.unit8.raoh.Ok;
import net.unit8.raoh.Path;
import net.unit8.raoh.Result;
import tools.jackson.databind.JsonNode;
import trial.出張.下書き;
import trial.出張.出張申請;
import trial.出張.却下する;
import trial.出張.却下するResult;
import trial.出張.却下済み;
import trial.出張.承認する;
import trial.出張.承認するResult;
import trial.出張.承認済み;
import trial.出張.提出する;
import trial.出張.提出するResult;
import trial.出張.提出済み;
import trial.出張.権限なし;
import trial.出張.理由が必要;
import trial.出張.社員が見つからない;

/**
 * 英語ワイヤの入力をモデルに通し、結果を英語ワイヤの本文と HTTP ステータスにする。
 * stateless な {@link TravelRequestController}（souther-trial と同じ /submit・/review）と、
 * 保存つきの {@link TravelRequestResourceController} の両方がここを通る。
 *
 * <p>業務上の「だめ」（理由不足・権限なし・台帳にいない）は例外ではなく結果のケースとして返る。
 */
@Component
class TravelWorkflow {

    /** HTTP の結果。{@code state} は遷移が成立したとき（提出済み・承認済み・却下済み）だけ入る。 */
    record Outcome(HttpStatus status, Object wireBody, Optional<出張申請> state) {
    }

    private final 提出する 提出する;
    private final 承認する 承認する;
    private final 却下する 却下する;

    TravelWorkflow(提出する 提出する, 承認する 承認する, 却下する 却下する) {
        this.提出する = 提出する;
        this.承認する = 承認する;
        this.却下する = 却下する;
    }

    /** 下書き（英語ワイヤ）を提出する。 */
    Outcome submit(JsonNode wireDraft) {
        return switch (下書き.jsonDecoder().decode(EnglishWire.toDomain(wireDraft))) {
            case Err<下書き> err -> invalid(err.issues());
            case Ok<下書き> ok -> {
                提出するResult 結果 = 提出する.apply(ok.value());
                Object wire = EnglishWire.toWire(提出するResult.encoder().encode(結果));
                // sealed なので、Souther 側にケースが増えればこの switch がコンパイルエラーになる。
                yield switch (結果) {
                    case 提出済み s -> new Outcome(HttpStatus.OK, wire, Optional.of(s));
                    case 理由が必要 r -> new Outcome(HttpStatus.UNPROCESSABLE_CONTENT, wire, Optional.empty());
                };
            }
        };
    }

    /** souther-trial の /review と同じ本文（{@code {"request":…,"decision":…}}）で審査する。 */
    Outcome review(JsonNode wireBody) {
        JsonNode body = EnglishWire.toDomain(wireBody);
        Result<提出済み> 申請 = 提出済み.jsonDecoder().decode(body.path("申請"), Path.ROOT.append("申請"));
        Result<ReviewDecision> 判断 = ReviewDecision.DECODER.decode(body.path("判断"), Path.ROOT.append("判断"));
        return switch (Result.map2(申請, 判断, this::dispatch)) {
            case Err<Outcome> err -> invalid(err.issues());
            case Ok<Outcome> ok -> ok.value();
        };
    }

    /** 保存済みの提出済み申請を、decision（英語ワイヤ）だけを受けて審査する。 */
    Outcome review(提出済み 申請, JsonNode wireDecision) {
        return switch (ReviewDecision.DECODER.decode(EnglishWire.toDomain(wireDecision), Path.ROOT)) {
            case Err<ReviewDecision> err -> invalid(err.issues());
            case Ok<ReviewDecision> ok -> dispatch(申請, ok.value());
        };
    }

    /** decision のタグで承認する／却下するへ振り分ける。 */
    private Outcome dispatch(提出済み 申請, ReviewDecision 判断) {
        return switch (判断) {
            case ReviewDecision.承認 承認 -> {
                承認するResult 結果 = 承認する.apply(申請, 承認.審査者());
                Object wire = EnglishWire.toWire(承認するResult.encoder().encode(結果));
                yield switch (結果) {
                    case 承認済み a -> new Outcome(HttpStatus.OK, wire, Optional.of(a));
                    case 権限なし n -> new Outcome(HttpStatus.FORBIDDEN, wire, Optional.empty());
                    case 社員が見つからない u -> new Outcome(HttpStatus.UNPROCESSABLE_CONTENT, wire, Optional.empty());
                };
            }
            case ReviewDecision.却下 却下 -> {
                却下するResult 結果 = 却下する.apply(申請, 却下.審査者(), 却下.却下コメント());
                Object wire = EnglishWire.toWire(却下するResult.encoder().encode(結果));
                yield switch (結果) {
                    case 却下済み r -> new Outcome(HttpStatus.OK, wire, Optional.of(r));
                    case 権限なし n -> new Outcome(HttpStatus.FORBIDDEN, wire, Optional.empty());
                    case 社員が見つからない u -> new Outcome(HttpStatus.UNPROCESSABLE_CONTENT, wire, Optional.empty());
                };
            }
        };
    }

    /** 保存済みの申請を英語ワイヤにする（一覧・取得用）。 */
    static Object toWire(出張申請 申請) {
        return EnglishWire.toWire(出張申請.encoder().encode(申請));
    }

    private static Outcome invalid(Issues issues) {
        return new Outcome(HttpStatus.BAD_REQUEST,
                Map.of("type", "InvalidInput", "issues", EnglishWire.issuesToWire(issues)), Optional.empty());
    }
}
