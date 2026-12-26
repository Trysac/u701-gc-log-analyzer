package io.github.trysac.gc_log_analyzer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** Tests for {@link GcLogParser}. */
class GcLogParserTest {

  @Test
  void parsesG1YoungEvent() {
    String line =
        "[1.234s][info][gc] GC(5) Pause Young (Normal) (G1 Evacuation Pause) 24M->4M(256M) 3.456ms";
    GcLogParser.Result result = GcLogParser.parse(Stream.of(line));
    List<GcEvent> events = result.getEvents();
    assertEquals(1, events.size());
    GcEvent event = events.get(0);
    assertEquals(5, event.getEventId());
    assertEquals(GcEvent.Collector.UNKNOWN, event.getCollector());
    assertEquals(GcEvent.Kind.YOUNG, event.getKind());
    assertEquals("G1 Evacuation Pause", event.getCause());
    assertEquals(24.0, event.getBeforeMb());
    assertEquals(4.0, event.getAfterMb());
    assertEquals(256.0, event.getHeapMb());
    assertEquals(3.456, event.getDurationMs());
    assertEquals(1.234, event.getUptimeSeconds());
  }

  @Test
  void parsesWithIsoDateDecoration() {
    String line =
        "[2023-01-01T10:00:00.123+0000][info][gc] GC(1) Pause Young (Normal) (G1 Evacuation Pause) 10M->5M(100M) 2.0ms";
    GcLogParser.Result result = GcLogParser.parse(Stream.of(line));
    assertEquals(1, result.getEvents().size());
    GcEvent event = result.getEvents().get(0);
    assertNull(event.getUptimeSeconds()); // no uptime decoration
  }

  @Test
  void parsesPaddedTags() {
    String line =
        "[1.000s][info][gc         ] GC(2) Pause Young (Allocation Failure) 20M->10M(200M) 5.0ms";
    GcLogParser.Result result = GcLogParser.parse(Stream.of(line));
    assertEquals(1, result.getEvents().size());
  }

  @Test
  void detectsCollectorFromUsingLine() {
    String line1 = "Using G1";
    String line2 =
        "[1.0s][info][gc] GC(1) Pause Young (Normal) (G1 Evacuation Pause) 10M->5M(100M) 1.0ms";
    GcLogParser.Result result = GcLogParser.parse(Stream.of(line1, line2));
    assertEquals(GcEvent.Collector.G1, result.getCollector());
    assertEquals(GcEvent.Collector.G1, result.getEvents().get(0).getCollector());
  }

  @Test
  void detectsParallelCollector() {
    String line1 = "Using Parallel";
    String line2 =
        "[1.0s][info][gc] GC(1) Pause Young (Normal) (Parallel Scavenge) 10M->5M(100M) 1.0ms";
    GcLogParser.Result result = GcLogParser.parse(Stream.of(line1, line2));
    assertEquals(GcEvent.Collector.PARALLEL, result.getCollector());
    assertEquals(GcEvent.Collector.PARALLEL, result.getEvents().get(0).getCollector());
  }

  @Test
  void parsesZgcPauseEvents() {
    String line1 = "Using The Z Garbage Collector";
    String line2 = "[0.100s][info][gc] GC(1) Pause Mark Start 0.500ms";
    String line3 = "[0.200s][info][gc] GC(2) Pause Mark End 0.300ms";
    String line4 = "[0.300s][info][gc] GC(3) Pause Relocate Start 0.400ms";
    GcLogParser.Result result = GcLogParser.parse(Stream.of(line1, line2, line3, line4));
    assertEquals(3, result.getEvents().size());
    assertEquals(GcEvent.Kind.ZGC_PAUSE_MARK_START, result.getEvents().get(0).getKind());
    assertEquals(GcEvent.Kind.ZGC_PAUSE_MARK_END, result.getEvents().get(1).getKind());
    assertEquals(GcEvent.Kind.ZGC_PAUSE_RELOCATE_START, result.getEvents().get(2).getKind());
  }

  @Test
  void ignoresConcurrentPhases() {
    String line1 = "Using G1";
    String line2 = "[1.0s][info][gc] GC(1) Concurrent Mark 10.0ms";
    GcLogParser.Result result = GcLogParser.parse(Stream.of(line1, line2));
    assertTrue(result.getEvents().isEmpty());
    assertEquals(1, result.getUnrecognizedCount());
  }

  @Test
  void countsUnrecognizedLinesAndShowsFirstFive() {
    String[] lines = {
      "garbage", "not a gc", "[info] no message", "bad GC(", "totally wrong", "another one"
    };
    GcLogParser.Result result = GcLogParser.parse(Stream.of(lines));
    assertEquals(lines.length, result.getUnrecognizedCount());
    assertEquals(5, result.getUnrecognizedExamples().size());
    assertEquals(lines[0], result.getUnrecognizedExamples().get(0));
    assertEquals(lines[4], result.getUnrecognizedExamples().get(4));
  }

  @Test
  void collectsEvidenceForAdvice() {
    String line1 = "[1.0s][info][gc] GC(1) Pause Full (System.gc()) 10M->5M(100M) 5.0ms";
    String line2 =
        "[2.0s][info][gc] GC(2) Pause Young (Normal) (G1 Evacuation Pause) 5M->4M(100M) 1.0ms";
    GcLogParser.Result result = GcLogParser.parse(Stream.of(line1, line2));
    assertTrue(result.getAdviceEvidence().containsKey("full-gc"));
    assertEquals(1, result.getAdviceEvidence().get("full-gc").size());
    assertEquals(line1, result.getAdviceEvidence().get("full-gc").get(0));
  }

  @Test
  void keepsLastFiveFullGcLinesAsLeakEvidenceWhenGrowing() {
    StringBuilder log = new StringBuilder("Using G1\n");
    int[] after = {10, 12, 14, 16, 18};
    for (int i = 0; i < after.length; i++) {
      log.append(
          "[%d.0s][info][gc] GC(%d) Pause Full (System.gc()) 40M->%dM(100M) 5.0ms\n"
              .formatted(i + 1, i, after[i]));
    }
    GcLogParser.Result result = GcLogParser.parse(log.toString().lines());
    assertEquals(5, result.getAdviceEvidence().get("possible-leak").size());
    assertTrue(result.getAdviceEvidence().get("possible-leak").get(4).contains("GC(4)"));
  }

  @Test
  void startLinesAreNotCountedAsUnrecognized() {
    String log =
        "Using G1\n"
            + "[1.0s][info][gc,start    ] GC(1) Pause Young (Normal) (G1 Evacuation Pause)\n"
            + "[1.0s][info][gc          ] GC(1) Pause Young (Normal) (G1 Evacuation Pause) 24M->4M(256M) 3.0ms\n";
    GcLogParser.Result result = GcLogParser.parse(log.lines());
    assertEquals(0, result.getUnrecognizedCount());
    assertEquals(1, result.getEvents().size());
  }

  @Test
  void throwsOnTooLongLine() {
    String longLine = "x".repeat(10001);
    org.junit.jupiter.api.Assertions.assertThrows(
        GcLogException.class, () -> GcLogParser.parse(Stream.of(longLine)));
  }
}
