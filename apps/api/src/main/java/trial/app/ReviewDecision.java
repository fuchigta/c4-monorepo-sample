package trial.app;

import java.util.Locale;
import java.util.Map;

import net.unit8.raoh.Path;
import net.unit8.raoh.Result;
import net.unit8.raoh.decode.Decoder;
import net.unit8.raoh.decode.Decoders;
import net.unit8.raoh.json.JsonDecoders;
import tools.jackson.databind.JsonNode;
import trial.出張.却下コメント;
import trial.出張.社員ID;

/**
 * ワイヤの decision を境界の中だけで持つ形。モデルの型ではなく、承認する／却下する の 2 つの behavior へ
 * 振り分けるためだけにある（souther-trial の findings 11 節）。
 * キーは EnglishWire が日本語にした後の名前（審査者・却下コメント）、ケースは type の値（承認・却下）。
 *
 * <p>souther-trial ではコントローラの内側にあった。このモノレポでは保存つきのエンドポイントからも使うので外に出した。
 */
sealed interface ReviewDecision {

    record 承認(社員ID 審査者) implements ReviewDecision {
    }

    record 却下(社員ID 審査者, 却下コメント 却下コメント) implements ReviewDecision {
    }

    /**
     * 以前モデルの直和 {@code 審査の判断 = 承認 | 却下} から生成されていたデコーダと同じ組み立て
     * （欠落は required、オブジェクトでなければ type_mismatch、あとは type での判別）にして、エラーの形を保つ。
     */
    Decoder<JsonNode, ReviewDecision> DECODER = new Decoder<>() {
        private final Decoder<JsonNode, ReviewDecision> byType = Decoders.discriminate("type",
                JsonDecoders.field("type", JsonDecoders.string()).asDecoder(),
                Decoders.variant("承認", JsonDecoders.field("審査者", 社員ID.jsonDecoder()).asDecoder().map(承認::new)),
                Decoders.variant("却下", JsonDecoders.combine(
                        JsonDecoders.field("審査者", 社員ID.jsonDecoder()),
                        JsonDecoders.field("却下コメント", 却下コメント.jsonDecoder())).map(却下::new)));

        @Override
        public Result<ReviewDecision> decode(JsonNode node, Path path) {
            if (node.isNull() || node.isMissingNode()) {
                return Result.fail(path, "required", "is required");
            }
            if (!node.isObject()) {
                return Result.fail(path, "type_mismatch", "expected object", Map.of(
                        "expected", "object", "actual", node.getNodeType().name().toLowerCase(Locale.ROOT)));
            }
            return byType.decode(node, path);
        }
    };
}
