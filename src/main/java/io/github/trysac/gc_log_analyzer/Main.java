package io.github.trysac.gc_log_analyzer;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** Command-line entry point for gc-log-analyzer. */
public final class Main {
  private Main() {}

  /**
   * Entry point.
   *
   * @param args command-line arguments
   */
  public static void main(String[] args) {
    int exitCode = run(args, System.out, System.err);
    if (exitCode != 0) {
      System.exit(exitCode);
    }
  }

  /**
   * Runs the CLI and returns the exit code.
   *
   * @param args command-line arguments
   * @param out standard output stream
   * @param err standard error stream
   * @return the exit code
   */
  public static int run(String[] args, PrintStream out, PrintStream err) {
    if (args.length < 1) {
      printUsage(err);
      return 2;
    }
    Path logFile = null;
    boolean json = false;
    double maxPauseMs = Double.POSITIVE_INFINITY;
    for (int i = 0; i < args.length; i++) {
      String arg = args[i];
      if (arg.equals("--json")) {
        json = true;
      } else if (arg.equals("--max-pause-ms")) {
        if (i + 1 >= args.length) {
          err.println("error: --max-pause-ms requires a value");
          return 2;
        }
        try {
          maxPauseMs = Double.parseDouble(args[++i]);
        } catch (NumberFormatException e) {
          err.println("error: invalid --max-pause-ms value");
          return 2;
        }
      } else if (arg.startsWith("--")) {
        err.println("error: unknown option: " + arg);
        return 2;
      } else {
        if (logFile != null) {
          err.println("error: multiple log files specified");
          return 2;
        }
        logFile = Path.of(arg);
      }
    }
    if (logFile == null) {
      err.println("error: no log file specified");
      return 2;
    }
    try {
      GcLogParser.Result result = parseLogFile(logFile);
      List<GcEvent> events = result.getEvents();
      if (events.isEmpty()) {
        err.println("error: no GC events found");
        return 2;
      }
      GcSummary summary = GcSummary.compute(events, result.getMinUptime(), result.getMaxUptime());
      List<Advice> advice = Advisor.advise(events, result.getAdviceEvidence());
      if (!Double.isInfinite(maxPauseMs)) {
        for (GcEvent event : events) {
          if (event.getDurationMs() > maxPauseMs) {
            return 1;
          }
        }
      }
      if (json) {
        printJson(out, result, summary, advice);
      } else {
        printText(out, result, summary, advice);
      }
      return 0;
    } catch (GcLogException e) {
      err.println("error: " + e.getMessage());
      return 2;
    } catch (IOException e) {
      err.println("error: cannot read file: " + e.getMessage());
      return 2;
    }
  }

  private static GcLogParser.Result parseLogFile(Path logFile) throws IOException {
    try (var lines = Files.lines(logFile)) {
      return GcLogParser.parse(lines);
    }
  }

  /** Returns the value as a quoted JSON string, escaping quotes, backslashes and control chars. */
  static String jsonString(String value) {
    StringBuilder sb = new StringBuilder("\"");
    for (int i = 0; i < value.length(); i++) {
      char c = value.charAt(i);
      switch (c) {
        case '"' -> sb.append("\\\"");
        case '\\' -> sb.append("\\\\");
        case '\n' -> sb.append("\\n");
        case '\r' -> sb.append("\\r");
        case '\t' -> sb.append("\\t");
        default -> {
          if (c < 0x20) {
            sb.append(String.format("\\u%04x", (int) c));
          } else {
            sb.append(c);
          }
        }
      }
    }
    return sb.append('"').toString();
  }

  private static void printUsage(PrintStream err) {
    err.println("Usage: gc-log-analyzer <log-file> [--json] [--max-pause-ms <ms>]");
  }

  private static void printText(
      PrintStream out, GcLogParser.Result result, GcSummary summary, List<Advice> advice) {
    out.println("Collector: " + result.getCollector());
    out.println("Pause count: " + summary.getPauseCount());
    out.printf("Total pause time: %.3f ms%n", summary.getTotalPauseMs());
    out.printf("P50 pause: %.3f ms%n", summary.getP50PauseMs());
    out.printf("P99 pause: %.3f ms%n", summary.getP99PauseMs());
    out.printf("Max pause: %.3f ms%n", summary.getMaxPauseMs());
    out.printf("Allocation rate: %.2f MB/s%n", summary.getAllocationRateMbPerSec());
    out.printf("Non-pause fraction: %.1f%%%n", summary.getNonPauseFraction() * 100);
    if (result.getUnrecognizedCount() > 0) {
      out.println("Unrecognized lines: " + result.getUnrecognizedCount());
      if (!result.getUnrecognizedExamples().isEmpty()) {
        out.println("Examples:");
        result.getUnrecognizedExamples().forEach(line -> out.println("  " + line));
      }
    }
    if (advice.isEmpty()) {
      out.println("no advice: nothing in the log supports a change");
    } else {
      out.println("Advice:");
      for (Advice a : advice) {
        out.println("  [" + a.id() + "] " + a.text());
        if (!a.evidence().isEmpty()) {
          out.println("    Evidence:");
          a.evidence().forEach(line -> out.println("      " + line));
        }
      }
    }
  }

  private static void printJson(
      PrintStream out, GcLogParser.Result result, GcSummary summary, List<Advice> advice) {
    StringBuilder sb = new StringBuilder();
    sb.append("{\n");
    sb.append("  \"collector\": \"").append(result.getCollector()).append("\",\n");
    sb.append("  \"summary\": {\n");
    sb.append("    \"pauseCount\": ").append(summary.getPauseCount()).append(",\n");
    sb.append("    \"totalPauseMs\": ").append(summary.getTotalPauseMs()).append(",\n");
    sb.append("    \"p50PauseMs\": ").append(summary.getP50PauseMs()).append(",\n");
    sb.append("    \"p99PauseMs\": ").append(summary.getP99PauseMs()).append(",\n");
    sb.append("    \"maxPauseMs\": ").append(summary.getMaxPauseMs()).append(",\n");
    sb.append("    \"allocationRateMbPerSec\": ")
        .append(summary.getAllocationRateMbPerSec())
        .append(",\n");
    sb.append("    \"nonPauseFraction\": ").append(summary.getNonPauseFraction()).append("\n");
    sb.append("  },\n");
    sb.append("  \"advice\": [\n");
    for (int i = 0; i < advice.size(); i++) {
      Advice a = advice.get(i);
      sb.append("    {\n");
      sb.append("      \"id\": \"").append(a.id()).append("\",\n");
      sb.append("      \"text\": \"").append(a.text()).append("\",\n");
      sb.append("      \"evidence\": [\n");
      for (int j = 0; j < a.evidence().size(); j++) {
        sb.append("        ").append(jsonString(a.evidence().get(j)));
        if (j < a.evidence().size() - 1) {
          sb.append(",");
        }
        sb.append("\n");
      }
      sb.append("      ]\n");
      sb.append("    }");
      if (i < advice.size() - 1) {
        sb.append(",");
      }
      sb.append("\n");
    }
    sb.append("  ],\n");
    sb.append("  \"unrecognizedLines\": {\n");
    sb.append("    \"count\": ").append(result.getUnrecognizedCount()).append(",\n");
    sb.append("    \"examples\": [\n");
    for (int i = 0; i < result.getUnrecognizedExamples().size(); i++) {
      sb.append("      ").append(jsonString(result.getUnrecognizedExamples().get(i)));
      if (i < result.getUnrecognizedExamples().size() - 1) {
        sb.append(",");
      }
      sb.append("\n");
    }
    sb.append("    ]\n");
    sb.append("  }\n");
    sb.append("}\n");
    out.print(sb.toString());
  }
}
