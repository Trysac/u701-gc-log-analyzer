package io.github.trysac.gc_log_analyzer;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/** Generates tuning advice based on parsed GC events and evidence lines. */
public final class Advisor {
  private Advisor() {}

  /**
   * Produces advice for a set of GC events.
   *
   * @param events the GC events
   * @param evidence a map from advice ID to supporting log lines
   * @return a list of advice, possibly empty if no advice applies
   */
  public static List<Advice> advise(List<GcEvent> events, Map<String, List<String>> evidence) {
    List<Advice> adviceList = new ArrayList<>();
    if (containsKind(events, GcEvent.Kind.FULL)) {
      List<String> lines = evidence.getOrDefault("full-gc", Collections.emptyList());
      adviceList.add(
          new Advice(
              "full-gc",
              "Full GC detected; consider tuning heap size or GC policy to reduce full collections.",
              lines));
    }
    if (containsCause(events, "To-space exhausted")) {
      List<String> lines = evidence.getOrDefault("evacuation-failure", Collections.emptyList());
      adviceList.add(
          new Advice(
              "evacuation-failure",
              "Evacuation failure: increase G1 heap region size or reduce allocation rate.",
              lines));
    }
    if (containsCause(events, "Allocation Stall")) {
      List<String> lines = evidence.getOrDefault("zgc-stall", Collections.emptyList());
      adviceList.add(
          new Advice(
              "zgc-stall",
              "ZGC allocation stall: increase heap size or reduce allocation pressure.",
              lines));
    }
    if (isPossibleLeak(events)) {
      List<String> lines = getLeakEvidence(events);
      adviceList.add(
          new Advice(
              "possible-leak",
              "Heap size after full GC is consistently increasing, possible memory leak.",
              lines));
    }
    return adviceList;
  }

  private static boolean containsKind(List<GcEvent> events, GcEvent.Kind kind) {
    return events.stream().anyMatch(e -> e.getKind() == kind);
  }

  private static boolean containsCause(List<GcEvent> events, String causeSubstring) {
    return events.stream().anyMatch(e -> e.getCause().contains(causeSubstring));
  }

  private static boolean isPossibleLeak(List<GcEvent> events) {
    List<Double> afterHeapSizes = new ArrayList<>();
    for (GcEvent event : events) {
      if (event.getKind() == GcEvent.Kind.FULL && event.getAfterMb() > 0) {
        afterHeapSizes.add(event.getAfterMb());
      }
    }
    if (afterHeapSizes.size() < 5) {
      return false;
    }
    List<Double> lastFive =
        afterHeapSizes.subList(afterHeapSizes.size() - 5, afterHeapSizes.size());
    for (int i = 1; i < lastFive.size(); i++) {
      if (lastFive.get(i) <= lastFive.get(i - 1)) {
        return false;
      }
    }
    return true;
  }

  private static List<String> getLeakEvidence(List<GcEvent> events) {
    List<GcEvent> fullEvents = new ArrayList<>();
    for (GcEvent event : events) {
      if (event.getKind() == GcEvent.Kind.FULL) {
        fullEvents.add(event);
      }
    }
    if (fullEvents.size() < 5) {
      return Collections.emptyList();
    }
    // We don't have original lines in events, so we cannot provide exact evidence.
    // For simplicity, we return empty list; in practice the parser would have collected the lines.
    return Collections.emptyList();
  }
}
