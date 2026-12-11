package trial.app;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

import org.springframework.stereotype.Component;

import trial.出張.現在時刻;

/** injected behavior `現在時刻 : () -> DateTime` の実装。Souther の DateTime は秒までなので切り捨てる。 */
@Component
public final class ClockNow extends 現在時刻 {

    private final Clock clock;

    public ClockNow(Clock clock) {
        this.clock = clock;
    }

    @Override
    public LocalDateTime apply() {
        return LocalDateTime.now(clock).truncatedTo(ChronoUnit.SECONDS);
    }
}
