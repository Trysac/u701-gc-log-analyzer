package io.github.trysac.gc_log_analyzer;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Aggregated statistics over a list of GC events. */
public final class GcSummary {
  private final int pauseCount;
  private final double totalPauseMs;
  private final double p50PauseMs;
  private final double p99PauseMs;
  private final double maxPauseMs;
  private final double allocationRateMbPerSec;
  private final double nonPauseFraction;

  private GcSummary(
      int pauseCount,
      double totalPauseMs,
      double p50PauseMs,
      double p99PauseMs,
      double maxPauseMs,
      double allocationRateMbPerSec,
      double nonPauseFraction) {
    this.pauseCount = pauseCount;
    this.totalPauseMs = totalPauseMs;
    this.p50PauseMs = p50PauseMs;
    this.p99PauseMs = p99PauseMs;
    this.maxPauseMs = maxPauseMs;
    this.allocationRateMbPerSec = allocationRateMbPerSec;
    this.nonPauseFraction = nonPauseFraction;
  }

  /**
   * Computes summary from events and uptime range.
   *
   * @param events the parsed GC events in chronological order
   * @param minUptime the earliest uptime in seconds, may be null if unknown
   * @param maxUptime the latest uptime in seconds, may be null if unknown
   * @return the summary
   */
  public static GcSummary compute(List<GcEvent> events, Double minUptime, Double maxUptime) {
    List<Double> pauseDurations = new ArrayList<>();
    double totalPauseMs = 0.0;
    for (GcEvent event : events) {
      if (isPauseEvent(event)) {
        double duration = event.getDurationMs();
        pauseDurations.add(duration);
        totalPauseMs += duration;
      }
    }
    Collections.sort(pauseDurations);
    int count = pauseDurations.size();
    double p50 = percentile(pauseDurations, 50);
    double p99 = percentile(pauseDurations, 99);
    double max = count > 0 ? pauseDurations.get(count - 1) : 0.0;
    double allocationRate = computeAllocationRate(events);
    double nonPauseFraction = computeNonPauseFraction(totalPauseMs, minUptime, maxUptime);
    return new GcSummary(count, totalPauseMs, p50, p99, max, allocationRate, nonPauseFraction);
  }

  private static boolean isPauseEvent(GcEvent event) {
    switch (event.getKind()) {
      case YOUNG:
      case FULL:
      case ZGC_PAUSE_MARK_START:
      case ZGC_PAUSE_MARK_END:
      case ZGC_PAUSE_RELOCATE_START:
        return true;
      default:
        return false;
    }
  }

  private static double percentile(List<Double> sorted, double p) {
    if (sorted.isEmpty()) {
      return 0.0;
    }
    int n = sorted.size();
    int rank = (int) Math.ceil(p / 100.0 * n);
    int index = Math.max(0, Math.min(rank - 1, n - 1));
    return sorted.get(index);
  }

  private static double computeAllocationRate(List<GcEvent> events) {
    double totalAllocatedMb = 0.0;
    double totalTimeSec = 0.0;
    for (int i = 0; i < events.size() - 1; i++) {
      GcEvent current = events.get(i);
      GcEvent next = events.get(i + 1);
      if (current.getUptimeSeconds() != null
          && next.getUptimeSeconds() != null
          && current.getAfterMb() > 0
          && next.getBeforeMb() > 0) {
        double timeDiff = next.getUptimeSeconds() - current.getUptimeSeconds();
        if (timeDiff > 0) {
          totalAllocatedMb += next.getBeforeMb() - current.getAfterMb();
          totalTimeSec += timeDiff;
        }
      }
    }
    return totalTimeSec > 0 ? totalAllocatedMb / totalTimeSec : 0.0;
  }

  private static double computeNonPauseFraction(
      double totalPauseMs, Double minUptime, Double maxUptime) {
    if (minUptime == null || maxUptime == null || maxUptime <= minUptime) {
      return 0.0;
    }
    double totalDurationMs = (maxUptime - minUptime) * 1000.0;
    if (totalDurationMs <= 0) {
      return 0.0;
    }
    return 1.0 - (totalPauseMs / totalDurationMs);
  }

  /**
   * Returns the number of pause events.
   *
   * @return the pause count
   */
  public int getPauseCount() {
    return pauseCount;
  }

  /**
   * Returns the total pause time in milliseconds.
   *
   * @return total pause time in milliseconds
   */
  public double getTotalPauseMs() {
    return totalPauseMs;
  }

  /**
   * Returns the 50th percentile pause in milliseconds.
   *
   * @return p50 pause in milliseconds
   */
  public double getP50PauseMs() {
    return p50PauseMs;
  }

  /**
   * Returns the 99th percentile pause in milliseconds.
   *
   * @return p99 pause in milliseconds
   */
  public double getP99PauseMs() {
    return p99PauseMs;
  }

  /**
   * Returns the longest pause in milliseconds.
   *
   * @return max pause in milliseconds
   */
  public double getMaxPauseMs() {
    return maxPauseMs;
  }

  /**
   * Returns the allocation rate in megabytes per second.
   *
   * @return allocation rate in MB/s
   */
  public double getAllocationRateMbPerSec() {
    return allocationRateMbPerSec;
  }

  /**
   * Returns the fraction of time without pauses.
   *
   * @return non-pause fraction
   */
  public double getNonPauseFraction() {
    return nonPauseFraction;
  }
}
