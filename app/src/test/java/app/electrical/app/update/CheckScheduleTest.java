package app.electrical.app.update;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class CheckScheduleTest {

    private static final Instant NOW = Instant.parse("2026-11-30T12:00:00Z");

    private static long ago(Duration d) {
        return NOW.minus(d).getEpochSecond();
    }

    @Test
    void aCheckOf24HoursAgoOrMoreIsDue() {
        assertThat(CheckSchedule.isDue(true, ago(Duration.ofHours(24)), NOW)).isTrue();
        assertThat(CheckSchedule.isDue(true, ago(Duration.ofDays(30)), NOW)).isTrue();
    }

    @Test
    void aCheckOf23HoursAgoIsNotDue() {
        assertThat(CheckSchedule.isDue(true, ago(Duration.ofHours(23)), NOW)).isFalse();
        assertThat(CheckSchedule.isDue(true, ago(Duration.ofHours(24).minusSeconds(1)), NOW)).isFalse();
    }

    @Test
    void neverCheckedIsDue() {
        assertThat(CheckSchedule.isDue(true, 0, NOW)).isTrue();
    }

    @Test
    void aDisabledCheckIsNeverDue() {
        assertThat(CheckSchedule.isDue(false, 0, NOW)).isFalse();
        assertThat(CheckSchedule.isDue(false, ago(Duration.ofDays(5)), NOW)).isFalse();
    }

    @Test
    void aLastCheckInTheFutureIsDue() {
        assertThat(CheckSchedule.isDue(true, NOW.plusSeconds(60).getEpochSecond(), NOW)).isTrue();
        assertThat(CheckSchedule.isDue(true, NOW.plus(Duration.ofDays(400)).getEpochSecond(), NOW)).isTrue();
    }
}
