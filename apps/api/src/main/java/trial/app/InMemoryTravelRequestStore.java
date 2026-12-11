package trial.app;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentSkipListMap;
import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.stereotype.Component;

import trial.出張.出張申請;

/** メモリ上の {@link TravelRequestStore}。再起動で消える。ID は TR-0001 からの連番（ゼロ埋めなので辞書順 = 提出順）。 */
@Component
final class InMemoryTravelRequestStore implements TravelRequestStore {

    private final ConcurrentSkipListMap<String, 出張申請> rows = new ConcurrentSkipListMap<>();
    private final AtomicInteger sequence = new AtomicInteger();

    @Override
    public String add(出張申請 申請) {
        String id = "TR-%04d".formatted(sequence.incrementAndGet());
        rows.put(id, 申請);
        return id;
    }

    @Override
    public Optional<Entry> find(String id) {
        return Optional.ofNullable(rows.get(id)).map(申請 -> new Entry(id, 申請));
    }

    @Override
    public List<Entry> list() {
        return rows.entrySet().stream().map(e -> new Entry(e.getKey(), e.getValue())).toList();
    }

    @Override
    public boolean replace(String id, 出張申請 expected, 出張申請 next) {
        return rows.replace(id, expected, next);
    }
}
