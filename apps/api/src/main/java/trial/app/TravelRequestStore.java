package trial.app;

import java.util.List;
import java.util.Optional;

import trial.出張.出張申請;

/**
 * 提出後の申請の置き場所。C4 モデルではデータベース（PostgreSQL）コンテナにあたる。
 * サンプルではメモリ実装（{@link InMemoryTravelRequestStore}）だけを置く（docs/wiki/api-spec.md の「割り切り」）。
 */
interface TravelRequestStore {

    record Entry(String id, 出張申請 申請) {
    }

    /** 新しい ID で保存し、その ID を返す。 */
    String add(出張申請 申請);

    Optional<Entry> find(String id);

    /** 提出順の一覧。 */
    List<Entry> list();

    /** 現在の状態が {@code expected} のときだけ {@code next} に差し替える（二重審査を防ぐ）。 */
    boolean replace(String id, 出張申請 expected, 出張申請 next);
}
