package trial.app;

import java.util.Map;

import org.springframework.stereotype.Component;

import net.unit8.raoh.Err;
import net.unit8.raoh.Ok;
import trial.出張.社員;
import trial.出張.社員ID;
import trial.出張.社員を引く;
import trial.出張.社員を引くResult;

/**
 * injected behavior `社員を引く : (社員ID: 社員ID) -> 社員 | 社員が見つからない` の実装。
 * 本来は社員台帳（DB や人事 API）を引く場所。試行なのでメモリ上の表で代用する。
 * 社員のコンストラクタは公開されていないので、生の値をデコーダに通して作る（不変条件もそこで検査される）。
 * 社員ID・氏名は newtype で、生の表現は裸の文字列。行の形は newtype 化の前後で同じで、
 * 空白だけの氏名は 氏名 の invariant（空でない）でデコードが落ちる。
 */
@Component
public final class InMemoryEmployeeDirectory extends 社員を引く {

    private static final Map<String, Map<String, Object>> ROWS = Map.of(
            "m-001", Map.of("社員ID", "m-001", "氏名", "山田 部長", "職位", "部長"),
            "x-001", Map.of("社員ID", "x-001", "氏名", "佐藤 役員", "職位", "役員"),
            "s-001", Map.of("社員ID", "s-001", "氏名", "鈴木 一般", "職位", "一般職"),
            "e-001", Map.of("社員ID", "e-001", "氏名", "田中 申請者", "職位", "一般職"));

    @Override
    public 社員を引くResult apply(社員ID 対象) {
        // 引数名を型と同じ「社員ID」にすると、Java では変数が型名を覆い隠す（社員ID.encoder() が変数経由の static 呼び出しになる）。
        var raw = ROWS.get(社員ID.encoder().encode(対象));
        if (raw == null) {
            return 社員が見つからない(); // 生成された基底クラスの protected ファクトリ
        }
        return switch (社員.decoder().decode(raw)) {
            case Ok<社員> ok -> ok.value();
            // 台帳の行が不変条件を破っているのは業務の結果ではなく基盤の故障なので、ケースにせず例外にする。
            case Err<社員> err -> throw new IllegalStateException("employee row is broken: " + err.issues().flatten());
        };
    }
}
