package io.github.trysac.gc_log_analyzer;

import java.util.Objects;

/** Represents a single garbage collection event parsed from a unified JVM log. */
public final class GcEvent {
  /** The garbage collector that produced this event. */
  public enum Collector {
    /** G1 garbage collector. */
    G1,
    /** Z garbage collector. */
    Z,
    /** Parallel garbage collector. */
    PARALLEL,
    /** Collector could not be determined from the log. */
    UNKNOWN
  }

  /** The kind of GC pause. */
  public enum Kind {
    /** Young generation collection. */
    YOUNG,
    /** Full collection. */
    FULL,
    /** ZGC pause marking start. */
    ZGC_PAUSE_MARK_START,
    /** ZGC pause marking end. */
    ZGC_PAUSE_MARK_END,
    /** ZGC pause relocating start. */
    ZGC_PAUSE_RELOCATE_START,
    /** Any other kind. */
    OTHER
  }

  private final long eventId;
  private final Collector collector;
  private final Kind kind;
  private final String cause;
  private final double beforeMb;
  private final double afterMb;
  private final double heapMb;
  private final double durationMs;
  private final Double uptimeSeconds;

  GcEvent(
      long eventId,
      Collector collector,
      Kind kind,
      String cause,
      double beforeMb,
      double afterMb,
      double heapMb,
      double durationMs,
      Double uptimeSeconds) {
    this.eventId = eventId;
    this.collector = Objects.requireNonNull(collector, "collector");
    this.kind = Objects.requireNonNull(kind, "kind");
    this.cause = Objects.requireNonNull(cause, "cause");
    this.beforeMb = beforeMb;
    this.afterMb = afterMb;
    this.heapMb = heapMb;
    this.durationMs = durationMs;
    this.uptimeSeconds = uptimeSeconds;
  }

  /**
   * Returns the GC event id.
   *
   * @return the event id
   */
  public long getEventId() {
    return eventId;
  }

  /**
   * Returns the collector that produced this event.
   *
   * @return the collector
   */
  public Collector getCollector() {
    return collector;
  }

  /**
   * Returns the pause kind.
   *
   * @return the kind
   */
  public Kind getKind() {
    return kind;
  }

  /**
   * Returns the cause text of the event.
   *
   * @return the cause
   */
  public String getCause() {
    return cause;
  }

  /**
   * Returns heap used before the event in megabytes.
   *
   * @return heap before in megabytes
   */
  public double getBeforeMb() {
    return beforeMb;
  }

  /**
   * Returns heap used after the event in megabytes.
   *
   * @return heap after in megabytes
   */
  public double getAfterMb() {
    return afterMb;
  }

  /**
   * Returns the configured heap size in megabytes.
   *
   * @return heap size in megabytes
   */
  public double getHeapMb() {
    return heapMb;
  }

  /**
   * Returns the pause duration in milliseconds.
   *
   * @return duration in milliseconds
   */
  public double getDurationMs() {
    return durationMs;
  }

  /**
   * Returns the uptime in seconds, or null when the log has no uptime decoration.
   *
   * @return uptime in seconds, or null
   */
  public Double getUptimeSeconds() {
    return uptimeSeconds;
  }
}
