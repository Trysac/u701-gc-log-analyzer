package io.github.trysac.gc_log_analyzer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Tests for the CLI. */
class MainTest {

  @TempDir Path tempDir;

  private Process start(String... args) throws IOException {
    List<String> command = new ArrayList<>();
    command.add("java");
    command.add("-cp");
    command.add(System.getProperty("java.class.path"));
    command.add("io.github.trysac.gc_log_analyzer.Main");
    command.addAll(List.of(args));
    ProcessBuilder pb = new ProcessBuilder(command);
    pb.redirectErrorStream(true);
    return pb.start();
  }

  private static String output(Process process) throws IOException {
    return new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
  }

  @Test
  void runsWithJsonOutput() throws IOException, InterruptedException {
    Path logFile = tempDir.resolve("gc.log");
    Files.writeString(
        logFile,
        "[1.0s][info][gc] GC(1) Pause Young (Normal) (G1 Evacuation Pause) 24M->4M(256M) 3.456ms\n");
    Process process = start(logFile.toString(), "--json");
    String output = output(process);
    int exitCode = process.waitFor();
    assertEquals(0, exitCode);
    assertTrue(output.contains("\"collector\":"));
  }

  @Test
  void exitsOneWhenMaxPauseExceeded() throws IOException, InterruptedException {
    Path logFile = tempDir.resolve("gc.log");
    Files.writeString(
        logFile,
        "[1.0s][info][gc] GC(1) Pause Young (Normal) (G1 Evacuation Pause) 24M->4M(256M) 60.0ms\n");
    Process process = start(logFile.toString(), "--max-pause-ms", "50");
    String output = output(process);
    int exitCode = process.waitFor();
    assertEquals(1, exitCode);
    assertTrue(output.isEmpty());
  }

  @Test
  void printsNoAdviceForCleanLog() throws IOException, InterruptedException {
    Path logFile = tempDir.resolve("clean.log");
    Files.writeString(
        logFile,
        "[1.0s][info][gc] GC(1) Pause Young (Normal) (G1 Evacuation Pause) 10M->5M(100M) 1.0ms\n"
            + "[2.0s][info][gc] GC(2) Pause Young (Normal) (G1 Evacuation Pause) 15M->6M(100M) 1.0ms\n");
    Process process = start(logFile.toString());
    String output = output(process);
    int exitCode = process.waitFor();
    assertEquals(0, exitCode);
    assertTrue(output.contains("no advice: nothing in the log supports a change"));
  }

  @Test
  void analyzesRealJvmFixtureAndExceedsMaxPause() throws IOException, InterruptedException {
    // real-jvm-g1.log was captured from JDK 25 with -Xlog:gc*:file=...:uptime,level,tags
    Path fixture = Path.of("src", "test", "resources", "fixtures", "real-jvm-g1.log");
    Process jsonProcess = start(fixture.toString(), "--json");
    String jsonOutput = output(jsonProcess);
    int jsonExit = jsonProcess.waitFor();
    assertEquals(0, jsonExit, jsonOutput);
    assertTrue(jsonOutput.contains("\"collector\": \"G1\""));
    assertTrue(jsonOutput.contains("\"pauseCount\": 32"));
    assertTrue(jsonOutput.contains("\"p50PauseMs\": 0.853"));
    assertTrue(jsonOutput.contains("\"p99PauseMs\": 85.775"));
    assertTrue(jsonOutput.contains("\"maxPauseMs\": 85.775"));

    Path slowLog = tempDir.resolve("slow.log");
    Files.writeString(
        slowLog,
        "[1.0s][info][gc] GC(1) Pause Young (Normal) (G1 Evacuation Pause) 24M->4M(256M) 60.0ms\n");
    Process slowProcess = start(slowLog.toString(), "--max-pause-ms", "50");
    String slowOutput = output(slowProcess);
    int slowExit = slowProcess.waitFor();
    assertEquals(1, slowExit, slowOutput);
  }

  @Test
  void exitsTwoWhenNoEvents() throws IOException, InterruptedException {
    Path logFile = tempDir.resolve("gc.log");
    Files.writeString(logFile, "no gc here\n");
    Process process = start(logFile.toString());
    String output = output(process);
    int exitCode = process.waitFor();
    assertEquals(2, exitCode);
    assertTrue(output.contains("error: no GC events found"));
  }

  @Test
  void exitsTwoOnMissingFile() throws IOException, InterruptedException {
    Path missing = tempDir.resolve("missing.log");
    Process process = start(missing.toString());
    String output = output(process);
    int exitCode = process.waitFor();
    assertEquals(2, exitCode);
    assertTrue(output.contains("error:"));
  }
}
