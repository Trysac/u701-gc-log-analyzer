package io.github.trysac.gc_log_analyzer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** In-process tests for {@link Main#run}. */
class MainRunTest {

  @TempDir Path tempDir;

  private record RunResult(int code, String out, String err) {}

  private static RunResult run(String... args) {
    ByteArrayOutputStream outBytes = new ByteArrayOutputStream();
    ByteArrayOutputStream errBytes = new ByteArrayOutputStream();
    int code =
        Main.run(
            args,
            new PrintStream(outBytes, true, StandardCharsets.UTF_8),
            new PrintStream(errBytes, true, StandardCharsets.UTF_8));
    return new RunResult(
        code, outBytes.toString(StandardCharsets.UTF_8), errBytes.toString(StandardCharsets.UTF_8));
  }

  private Path writeLog(String name, String content) throws IOException {
    Path file = tempDir.resolve(name);
    Files.writeString(file, content, StandardCharsets.UTF_8);
    return file;
  }

  @Test
  void printsJsonWithAdviceEvidenceAndUnrecognized() throws IOException {
    Path log =
        writeLog(
            "mixed.log",
            "Using G1\n"
                + "[1.0s][info][gc] GC(1) Pause Full (System.gc()) 10M->5M(100M) 5.0ms\n"
                + "[2.0s][info][gc] GC(2) Pause Young (To-space exhausted) 10M->8M(100M) 2.0ms\n"
                + "garbage one\n"
                + "garbage two\n");
    RunResult result = run(log.toString(), "--json");
    assertEquals(0, result.code());
    assertTrue(result.out().contains("\"collector\": \"G1\""));
    assertTrue(result.out().contains("\"id\": \"full-gc\""));
    assertTrue(result.out().contains("\"id\": \"evacuation-failure\""));
    assertTrue(result.out().contains("\"count\": 2"));
    assertTrue(result.out().contains("garbage one"));
    assertTrue(result.err().isEmpty());
  }

  @Test
  void printsTextWithAdviceAndExamples() throws IOException {
    Path log =
        writeLog(
            "text.log",
            "[1.0s][info][gc] GC(1) Pause Full (System.gc()) 10M->5M(100M) 5.0ms\n"
                + "not a gc line\n");
    RunResult result = run(log.toString());
    assertEquals(0, result.code());
    assertTrue(result.out().contains("Collector: UNKNOWN"));
    assertTrue(result.out().contains("Unrecognized lines: 1"));
    assertTrue(result.out().contains("Examples:"));
    assertTrue(result.out().contains("Advice:"));
    assertTrue(result.out().contains("Evidence:"));
  }

  @Test
  void maxPauseWithinLimitExitsZero() throws IOException {
    Path log =
        writeLog(
            "fast.log",
            "[1.0s][info][gc] GC(1) Pause Young (Normal) (G1 Evacuation Pause) 10M->5M(100M) 4.0ms\n");
    RunResult result = run(log.toString(), "--max-pause-ms", "50");
    assertEquals(0, result.code());
  }

  @Test
  void maxPauseExceededExitsOne() throws IOException {
    Path log =
        writeLog(
            "slow.log",
            "[1.0s][info][gc] GC(1) Pause Young (Normal) (G1 Evacuation Pause) 10M->5M(100M) 60.0ms\n");
    RunResult result = run(log.toString(), "--max-pause-ms", "50");
    assertEquals(1, result.code());
  }

  @Test
  void argumentErrorsExitTwo() {
    RunResult noArgs = run();
    assertEquals(2, noArgs.code());
    assertTrue(noArgs.err().contains("Usage: gc-log-analyzer"));

    RunResult missingValue = run("log.txt", "--max-pause-ms");
    assertEquals(2, missingValue.code());
    assertTrue(missingValue.err().contains("requires a value"));

    RunResult invalidValue = run("log.txt", "--max-pause-ms", "abc");
    assertEquals(2, invalidValue.code());
    assertTrue(invalidValue.err().contains("invalid --max-pause-ms value"));

    RunResult unknown = run("--bogus");
    assertEquals(2, unknown.code());
    assertTrue(unknown.err().contains("unknown option"));

    RunResult multiple = run("a.log", "b.log");
    assertEquals(2, multiple.code());
    assertTrue(multiple.err().contains("multiple log files"));

    RunResult noFile = run("--json");
    assertEquals(2, noFile.code());
    assertTrue(noFile.err().contains("no log file specified"));
  }

  @Test
  void fileErrorsExitTwo() throws IOException {
    Path empty = writeLog("empty.log", "no gc here\n");
    RunResult noEvents = run(empty.toString());
    assertEquals(2, noEvents.code());
    assertTrue(noEvents.err().contains("error: no GC events found"));

    RunResult missing = run(tempDir.resolve("missing.log").toString());
    assertEquals(2, missing.code());
    assertTrue(missing.err().contains("error: cannot read file"));

    Path longLine = writeLog("long.log", "x".repeat(10_001));
    RunResult tooLong = run(longLine.toString());
    assertEquals(2, tooLong.code());
    assertTrue(tooLong.err().contains("exceeds maximum length"));
  }

  @Test
  void jsonEscapesQuotesInUnrecognizedLines() throws IOException {
    Path log = writeLog("quoted.log", "Using G1\n" + "odd \"quoted\" \\ line\n");
    RunResult result = run(log.toString(), "--json");
    assertEquals(2, result.code());
    assertEquals(0, Main.jsonString("plain").indexOf('"'));
    assertEquals("\"odd \\\"quoted\\\" \\\\ line\"", Main.jsonString("odd \"quoted\" \\ line"));
  }

  @Test
  void jsonWithoutAdviceHasEmptyArrays() throws IOException {
    Path log =
        writeLog(
            "plain.log",
            "[1.0s][info][gc] GC(1) Pause Young (Normal) (G1 Evacuation Pause) 10M->5M(100M) 1.0ms\n");
    RunResult result = run(log.toString(), "--json");
    assertEquals(0, result.code());
    assertTrue(result.out().contains("\"advice\": [\n  ]"));
    assertTrue(result.out().contains("\"examples\": [\n    ]"));
  }
}
