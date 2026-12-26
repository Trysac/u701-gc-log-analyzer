package io.github.trysac.gc_log_analyzer;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Tests for {@link GcSummary}. */
class GcSummaryTest {

  @Test
  void computesPercentilesNearestRank() {
    List<GcEvent> events = new ArrayList<>();
    events.add(createEvent(1, 1.0, 1.0));
    events.add(createEvent(2, 2.0, 2.0));
    events.add(createEvent(3, 3.0, 3.0));
    events.add(createEvent(4, 4.0, 4.0));
    events.add(createEvent(5, 100.0, 5.0));
    GcSummary summary = GcSummary.compute(events, 0.0, 11.0);
    assertEquals(110.0, summary.getTotalPauseMs());
    assertEquals(3.0, summary.getP50PauseMs());
    assertEquals(100.0, summary.getP99PauseMs());
    assertEquals(100.0, summary.getMaxPauseMs());
  }

  @Test
  void reportsAcceptanceFiguresAsText() {
    List<GcEvent> events = new ArrayList<>();
    events.add(createEvent(1, 1.0, 0.0));
    events.add(createEvent(2, 2.0, 1.0));
    events.add(createEvent(3, 3.0, 2.0));
    events.add(createEvent(4, 4.0, 3.0));
    events.add(createEvent(5, 100.0, 4.0));
    GcSummary summary = GcSummary.compute(events, 0.0, 11.0);
    Map<String, Double> percentiles =
        Map.of("p50", summary.getP50PauseMs(), "p99", summary.getP99PauseMs());
    double p50 = percentiles.get("p50");
    double p99 = percentiles.get("p99");
    assertEquals(3.0, p50, 1e-9);
    assertEquals(100.0, p99, 1e-9);
    assertEquals("110 ms", String.format(Locale.ROOT, "%.0f ms", summary.getTotalPauseMs()));
    assertEquals(
        "99.0 %",
        String.format(Locale.ROOT, "%.1f %%", summary.getNonPauseFraction() * 100),
        "1 - pauses / duration");
  }

  @Test
  void computesNonPauseFraction() {
    List<GcEvent> events = List.of(createEvent(1, 100.0, 1.0), createEvent(2, 10.0, 5.0));
    GcSummary summary = GcSummary.compute(events, 0.0, 11.0);
    double expected = 1.0 - 110.0 / (11.0 * 1000);
    assertEquals(expected, summary.getNonPauseFraction(), 1e-6);
  }

  @Test
  void computesAllocationRate() {
    GcEvent first =
        new GcEvent(1, GcEvent.Collector.G1, GcEvent.Kind.YOUNG, "", 0, 4.0, 256.0, 1.0, 0.0);
    GcEvent second =
        new GcEvent(2, GcEvent.Collector.G1, GcEvent.Kind.YOUNG, "", 24.0, 4.0, 256.0, 1.0, 2.0);
    List<GcEvent> events = List.of(first, second);
    GcSummary summary = GcSummary.compute(events, 0.0, 2.0);
    assertEquals(10.0, summary.getAllocationRateMbPerSec());
    assertEquals(
        "10.0 MB/s", String.format(Locale.ROOT, "%.1f MB/s", summary.getAllocationRateMbPerSec()));
  }

  @Test
  void computesZeroAllocationRateWhenMissingData() {
    GcEvent first =
        new GcEvent(1, GcEvent.Collector.G1, GcEvent.Kind.YOUNG, "", 0, 4.0, 256.0, 1.0, null);
    GcEvent second =
        new GcEvent(2, GcEvent.Collector.G1, GcEvent.Kind.YOUNG, "", 24.0, 4.0, 256.0, 1.0, 2.0);
    List<GcEvent> events = List.of(first, second);
    GcSummary summary = GcSummary.compute(events, 0.0, 2.0);
    assertEquals(0.0, summary.getAllocationRateMbPerSec());
  }

  private GcEvent createEvent(long id, double duration, double uptime) {
    return new GcEvent(
        id, GcEvent.Collector.UNKNOWN, GcEvent.Kind.YOUNG, "test", 0, 0, 0, duration, uptime);
  }
}
