package io.github.trysac.gc_log_analyzer;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.Reader;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Parses unified JVM garbage collection logs (JDK 9+) into events and metadata.
 *
 * <p>The parser is streaming-friendly: it does not retain raw input lines except for those needed
 * as evidence for advice. It enforces a maximum line length and a maximum number of retained
 * evidence lines.
 */
public final class GcLogParser {
  private static final int MAX_LINE_LENGTH = 10_000;
  private static final int MAX_EVIDENCE_LINES_PER_ADVICE = 10;
  private static final int MAX_UNRECOGNIZED_EXAMPLES = 5;
  private static final int LEAK_WINDOW = 5;

  private static final Pattern UPTIME_PATTERN = Pattern.compile("^(\\d+(?:\\.\\d+)?)s$");
  private static final Pattern GC_EVENT_PATTERN = Pattern.compile("^GC\\((\\d+)\\)\\s+(.*)$");
  private static final Pattern HEAP_STATS_PATTERN =
      Pattern.compile("^(.*?)\\s+(\\d+)M->(\\d+)M\\((\\d+)M\\)\\s+(\\d+(?:\\.\\d+)?)ms$");
  private static final Pattern DURATION_ONLY_PATTERN =
      Pattern.compile("^(.*?)\\s+(\\d+(?:\\.\\d+)?)ms$");

  /** Result of parsing: events and collected metadata. */
  public static final class Result {
    private final List<GcEvent> events;
    private final GcEvent.Collector collector;
    private final int unrecognizedCount;
    private final List<String> unrecognizedExamples;
    private final Map<String, List<String>> adviceEvidence;
    private final double minUptime;
    private final double maxUptime;

    Result(
        List<GcEvent> events,
        GcEvent.Collector collector,
        int unrecognizedCount,
        List<String> unrecognizedExamples,
        Map<String, List<String>> adviceEvidence,
        double minUptime,
        double maxUptime) {
      this.events = List.copyOf(events);
      this.collector = collector;
      this.unrecognizedCount = unrecognizedCount;
      this.unrecognizedExamples = List.copyOf(unrecognizedExamples);
      this.adviceEvidence = new HashMap<>();
      adviceEvidence.forEach((k, v) -> this.adviceEvidence.put(k, List.copyOf(v)));
      this.minUptime = minUptime;
      this.maxUptime = maxUptime;
    }

    /**
     * Returns the parsed GC events in log order.
     *
     * @return the events
     */
    public List<GcEvent> getEvents() {
      return events;
    }

    /**
     * Returns the collector found in the log.
     *
     * @return the collector
     */
    public GcEvent.Collector getCollector() {
      return collector;
    }

    /**
     * Returns the number of lines that were not understood.
     *
     * @return the unrecognized line count
     */
    public int getUnrecognizedCount() {
      return unrecognizedCount;
    }

    /**
     * Returns the first unrecognized lines, at most five.
     *
     * @return unrecognized line examples
     */
    public List<String> getUnrecognizedExamples() {
      return List.copyOf(unrecognizedExamples);
    }

    /**
     * Returns the evidence lines collected for each advice identifier.
     *
     * @return evidence by advice id
     */
    public Map<String, List<String>> getAdviceEvidence() {
      return Map.copyOf(adviceEvidence);
    }

    /**
     * Returns the earliest uptime in seconds, or zero when unknown.
     *
     * @return the earliest uptime in seconds
     */
    public double getMinUptime() {
      return minUptime;
    }

    /**
     * Returns the latest uptime in seconds, or zero when unknown.
     *
     * @return the latest uptime in seconds
     */
    public double getMaxUptime() {
      return maxUptime;
    }
  }

  private GcLogParser() {}

  /**
   * Parses lines from a stream (e.g., from a file). The stream is consumed and closed.
   *
   * @param lines a stream of log lines
   * @return the parsing result
   * @throws GcLogException if the stream cannot be read
   */
  public static Result parse(Stream<String> lines) {
    try (Stream<String> stream = lines) {
      return parseInternal(stream);
    }
  }

  /**
   * Parses lines from a Reader. The reader is closed after parsing.
   *
   * @param reader the reader
   * @return the parsing result
   * @throws GcLogException if an I/O error occurs
   */
  public static Result parse(Reader reader) {
    try (BufferedReader buffered = new BufferedReader(reader)) {
      return parseInternal(buffered.lines());
    } catch (IOException e) {
      throw new GcLogException("failed to read log: " + e.getMessage(), e);
    }
  }

  private static Result parseInternal(Stream<String> lines) {
    GcEvent.Collector collector = GcEvent.Collector.UNKNOWN;
    int unrecognizedCount = 0;
    List<String> unrecognizedExamples = new ArrayList<>();
    Map<String, List<String>> adviceEvidence = new HashMap<>();
    List<GcEvent> events = new ArrayList<>();
    double minUptime = Double.MAX_VALUE;
    double maxUptime = Double.MIN_VALUE;
    boolean hasUptime = false;
    Deque<String> lastFullLines = new ArrayDeque<>();
    Deque<Double> lastFullAfterMb = new ArrayDeque<>();

    for (String rawLine : (Iterable<String>) lines::iterator) {
      String line = rawLine.strip();
      if (line.isEmpty()) {
        continue;
      }
      if (line.length() > MAX_LINE_LENGTH) {
        throw new GcLogException("line exceeds maximum length of " + MAX_LINE_LENGTH);
      }
      // Check collector line
      if (line.contains("Using G1")) {
        collector = GcEvent.Collector.G1;
        continue;
      }
      if (line.contains("Using The Z Garbage Collector")) {
        collector = GcEvent.Collector.Z;
        continue;
      }
      if (line.contains("Using Parallel")) {
        collector = GcEvent.Collector.PARALLEL;
        continue;
      }
      // Extract decorations and message
      List<String> decorations = extractDecorations(line);
      if (isStartLine(decorations)) {
        // "[gc,start]" lines announce a pause; the matching end line carries the figures.
        continue;
      }
      String message = extractMessage(line);
      if (message == null) {
        unrecognizedCount++;
        if (unrecognizedExamples.size() < MAX_UNRECOGNIZED_EXAMPLES) {
          unrecognizedExamples.add(line);
        }
        continue;
      }
      Double uptime = null;
      for (String decoration : decorations) {
        String content = Text.stripBrackets(decoration);
        Matcher uptimeMatcher = UPTIME_PATTERN.matcher(content);
        if (uptimeMatcher.matches()) {
          uptime = Double.parseDouble(uptimeMatcher.group(1));
          if (!hasUptime) {
            hasUptime = true;
            minUptime = uptime;
            maxUptime = uptime;
          } else {
            minUptime = Math.min(minUptime, uptime);
            maxUptime = Math.max(maxUptime, uptime);
          }
          break;
        }
      }
      Matcher eventMatcher = GC_EVENT_PATTERN.matcher(message);
      if (!eventMatcher.matches()) {
        unrecognizedCount++;
        if (unrecognizedExamples.size() < MAX_UNRECOGNIZED_EXAMPLES) {
          unrecognizedExamples.add(line);
        }
        continue;
      }
      long eventId = Long.parseLong(eventMatcher.group(1));
      String eventDesc = eventMatcher.group(2);
      ParsedEvent parsed = parseEventDescription(eventDesc);
      if (parsed == null) {
        unrecognizedCount++;
        if (unrecognizedExamples.size() < MAX_UNRECOGNIZED_EXAMPLES) {
          unrecognizedExamples.add(line);
        }
        continue;
      }
      GcEvent event =
          new GcEvent(
              eventId,
              collector,
              parsed.kind,
              parsed.cause,
              parsed.beforeMb,
              parsed.afterMb,
              parsed.heapMb,
              parsed.durationMs,
              uptime);
      events.add(event);
      // Collect evidence for advice
      if (event.getKind() == GcEvent.Kind.FULL) {
        addEvidence(adviceEvidence, "full-gc", line);
      }
      if (event.getCause().contains("To-space exhausted")) {
        addEvidence(adviceEvidence, "evacuation-failure", line);
      }
      if (event.getCause().contains("Allocation Stall")) {
        addEvidence(adviceEvidence, "zgc-stall", line);
      }
      if (event.getKind() == GcEvent.Kind.FULL && event.getAfterMb() > 0) {
        lastFullLines.addLast(line);
        lastFullAfterMb.addLast(event.getAfterMb());
        if (lastFullLines.size() > LEAK_WINDOW) {
          lastFullLines.removeFirst();
          lastFullAfterMb.removeFirst();
        }
      }
    }
    if (isGrowing(lastFullAfterMb)) {
      adviceEvidence.put("possible-leak", new ArrayList<>(lastFullLines));
    }
    if (!hasUptime) {
      minUptime = 0;
      maxUptime = 0;
    }
    return new Result(
        events,
        collector,
        unrecognizedCount,
        unrecognizedExamples,
        adviceEvidence,
        minUptime,
        maxUptime);
  }

  private static boolean isStartLine(List<String> decorations) {
    for (String decoration : decorations) {
      String tags = Text.stripBrackets(decoration).replace(" ", "");
      if (tags.equals("gc,start") || tags.endsWith(",start")) {
        return true;
      }
    }
    return false;
  }

  /** True when the last {@link #LEAK_WINDOW} full-GC heap sizes strictly increase. */
  private static boolean isGrowing(Deque<Double> afterMb) {
    if (afterMb.size() < LEAK_WINDOW) {
      return false;
    }
    Double previous = null;
    for (double current : afterMb) {
      if (previous != null && current <= previous) {
        return false;
      }
      previous = current;
    }
    return true;
  }

  private static List<String> extractDecorations(String line) {
    List<String> decorations = new ArrayList<>();
    int start = 0;
    while (start < line.length() && line.charAt(start) == '[') {
      int end = line.indexOf(']', start);
      if (end == -1) {
        break;
      }
      decorations.add(line.substring(start, end + 1));
      start = end + 1;
      while (start < line.length() && Character.isWhitespace(line.charAt(start))) {
        start++;
      }
    }
    return decorations;
  }

  private static String extractMessage(String line) {
    int lastClose = line.lastIndexOf(']');
    if (lastClose == -1) {
      return line;
    }
    return line.substring(lastClose + 1).trim();
  }

  private static final class ParsedEvent {
    final GcEvent.Kind kind;
    final String cause;
    final double beforeMb;
    final double afterMb;
    final double heapMb;
    final double durationMs;

    ParsedEvent(
        GcEvent.Kind kind,
        String cause,
        double beforeMb,
        double afterMb,
        double heapMb,
        double durationMs) {
      this.kind = kind;
      this.cause = cause;
      this.beforeMb = beforeMb;
      this.afterMb = afterMb;
      this.heapMb = heapMb;
      this.durationMs = durationMs;
    }
  }

  private static ParsedEvent parseEventDescription(String desc) {
    // Try heap stats pattern
    Matcher heapMatcher = HEAP_STATS_PATTERN.matcher(desc);
    if (heapMatcher.matches()) {
      String phasePart = heapMatcher.group(1);
      double before = Double.parseDouble(heapMatcher.group(2));
      double after = Double.parseDouble(heapMatcher.group(3));
      double heap = Double.parseDouble(heapMatcher.group(4));
      double duration = Double.parseDouble(heapMatcher.group(5));
      GcEvent.Kind kind = determineKind(phasePart);
      if (kind == null) {
        return null;
      }
      String cause = extractCause(phasePart);
      return new ParsedEvent(kind, cause, before, after, heap, duration);
    }
    // Try duration only (ZGC)
    Matcher durationMatcher = DURATION_ONLY_PATTERN.matcher(desc);
    if (durationMatcher.matches()) {
      String phasePart = durationMatcher.group(1);
      double duration = Double.parseDouble(durationMatcher.group(2));
      GcEvent.Kind kind = determineKind(phasePart);
      if (kind == null) {
        return null;
      }
      String cause = phasePart;
      return new ParsedEvent(kind, cause, 0, 0, 0, duration);
    }
    return null;
  }

  private static GcEvent.Kind determineKind(String phasePart) {
    if (phasePart.startsWith("Pause Young")) {
      return GcEvent.Kind.YOUNG;
    } else if (phasePart.startsWith("Pause Full")) {
      return GcEvent.Kind.FULL;
    } else if (phasePart.startsWith("Pause Mark Start")) {
      return GcEvent.Kind.ZGC_PAUSE_MARK_START;
    } else if (phasePart.startsWith("Pause Mark End")) {
      return GcEvent.Kind.ZGC_PAUSE_MARK_END;
    } else if (phasePart.startsWith("Pause Relocate Start")) {
      return GcEvent.Kind.ZGC_PAUSE_RELOCATE_START;
    } else {
      return null;
    }
  }

  private static String extractCause(String phasePart) {
    int lastOpen = phasePart.lastIndexOf('(');
    if (lastOpen >= 0) {
      int lastClose = phasePart.lastIndexOf(')');
      if (lastClose > lastOpen) {
        return phasePart.substring(lastOpen + 1, lastClose).trim();
      }
    }
    return phasePart;
  }

  private static void addEvidence(
      Map<String, List<String>> adviceEvidence, String adviceId, String line) {
    List<String> lines = adviceEvidence.computeIfAbsent(adviceId, k -> new ArrayList<>());
    if (lines.size() < MAX_EVIDENCE_LINES_PER_ADVICE) {
      lines.add(line);
    }
  }
}
