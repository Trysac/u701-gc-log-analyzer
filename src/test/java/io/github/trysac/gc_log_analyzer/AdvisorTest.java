package io.github.trysac.gc_log_analyzer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Tests for {@link Advisor}. */
class AdvisorTest {

  @Test
  void fullGcAdvice() {
    GcEvent event =
        new GcEvent(
            1, GcEvent.Collector.G1, GcEvent.Kind.FULL, "System.gc()", 10, 5, 100, 5.0, 1.0);
    Map<String, List<String>> evidence = Map.of("full-gc", List.of("line"));
    List<Advice> advice = Advisor.advise(List.of(event), evidence);
    assertEquals(1, advice.size());
    assertEquals("full-gc", advice.get(0).id());
    assertTrue(advice.get(0).text().contains("Full GC"));
  }

  @Test
  void evacuationFailureAdvice() {
    GcEvent event =
        new GcEvent(
            1,
            GcEvent.Collector.G1,
            GcEvent.Kind.YOUNG,
            "To-space exhausted",
            10,
            8,
            100,
            2.0,
            1.0);
    Map<String, List<String>> evidence = Map.of("evacuation-failure", List.of("line"));
    List<Advice> advice = Advisor.advise(List.of(event), evidence);
    assertEquals(1, advice.size());
    assertEquals("evacuation-failure", advice.get(0).id());
  }

  @Test
  void zgcStallAdvice() {
    GcEvent event =
        new GcEvent(
            1, GcEvent.Collector.Z, GcEvent.Kind.YOUNG, "Allocation Stall", 0, 0, 0, 1.0, 1.0);
    Map<String, List<String>> evidence = Map.of("zgc-stall", List.of("line"));
    List<Advice> advice = Advisor.advise(List.of(event), evidence);
    assertEquals(1, advice.size());
    assertEquals("zgc-stall", advice.get(0).id());
  }

  @Test
  void possibleLeakAdvice() {
    List<GcEvent> events = new ArrayList<>();
    for (int i = 0; i < 5; i++) {
      events.add(
          new GcEvent(
              i, GcEvent.Collector.G1, GcEvent.Kind.FULL, "", 0, 10 + i * 2, 100, 1.0, i * 1.0));
    }
    List<Advice> advice = Advisor.advise(events, Collections.emptyMap());
    assertTrue(advice.stream().anyMatch(a -> a.id().equals("possible-leak")));
  }

  @Test
  void noPossibleLeakIfNotGrowing() {
    List<GcEvent> events = new ArrayList<>();
    for (int i = 0; i < 5; i++) {
      events.add(
          new GcEvent(
              i, GcEvent.Collector.G1, GcEvent.Kind.FULL, "", 0, 10 + (i % 2), 100, 1.0, i * 1.0));
    }
    List<Advice> advice = Advisor.advise(events, Collections.emptyMap());
    assertTrue(advice.stream().noneMatch(a -> a.id().equals("possible-leak")));
  }

  @Test
  void noAdviceForCleanLog() {
    GcEvent event =
        new GcEvent(1, GcEvent.Collector.G1, GcEvent.Kind.YOUNG, "Normal", 10, 5, 100, 1.0, 1.0);
    List<Advice> advice = Advisor.advise(List.of(event), Collections.emptyMap());
    assertTrue(advice.isEmpty());
  }
}
