# GC Log Analyzer

[![Build Status](https://img.shields.io/github/actions/workflow/status/Trysac/u701-gc-log-analyzer/ci.yml?branch=main)](https://github.com/Trysac/u701-gc-log-analyzer/actions)
[![License](https://img.shields.io/badge/license-MIT-blue.svg)](LICENSE)

Garbage collection logs are long, change with each collector and end in guesses about flags. This tool reads unified JVM GC logs (JDK 9+), computes pause figures, allocation rate and non-pause fraction, and gives advice only when lines of the log support it.

## Installation

The package is not yet published. Install from the repository:

```bash
git clone https://github.com/Trysac/u701-gc-log-analyzer.git
cd u701-gc-log-analyzer
mvn package
```

Run the CLI from the built classes:

```bash
java -cp target/classes io.github.trysac.gc_log_analyzer.Main gc.log --json
```

## Usage

CLI options:

- `--json`: print JSON instead of text.
- `--max-pause-ms <ms>`: exit 1 when any parsed pause is longer than the given value.
- The log file is the only positional argument.

```bash
gc-log-analyzer gc.log --json
gc-log-analyzer gc.log --max-pause-ms 50
```

The parser reads logs produced with `-Xlog:gc*`. Example text output for the fixture `src/test/resources/fixtures/real-jvm-g1.log` (captured from JDK 25; evidence and unrecognized examples truncated):

```
Collector: G1
Pause count: 32
Total pause time: 155.857 ms
P50 pause: 0.853 ms
P99 pause: 85.775 ms
Max pause: 85.775 ms
Allocation rate: 5506.38 MB/s
Non-pause fraction: 94.2%
Unrecognized lines: 652
Advice:
  [full-gc] Full GC detected; consider tuning heap size or GC policy to reduce full collections.
    Evidence:
      [2.554s][info][gc             ] GC(4) Pause Full (System.gc()) 406M->403M(512M) 5.930ms
      ...
```

Library example:

```java
import io.github.trysac.gc_log_analyzer.*;
import java.nio.file.*;
public class Demo {
  public static void main(String[] args) throws Exception {
    var r = GcLogParser.parse(Files.lines(Path.of(args[0])));
    var s = GcSummary.compute(r.getEvents(), r.getMinUptime(), r.getMaxUptime());
    var a = Advisor.advise(r.getEvents(), r.getAdviceEvidence());
    System.out.println(s.getP50PauseMs() + " " + a);
  }
}
```

Public API summary:

- `GcLogParser.parse(Stream<String>)` and `GcLogParser.parse(Reader)` return `Result`. The stream is consumed and closed; the reader is closed. A line longer than 10,000 characters throws `GcLogException`; I/O errors from a reader throw `GcLogException` with the I/O error as cause.
- `GcLogParser.Result` exposes `getEvents()`, `getCollector()`, `getUnrecognizedCount()`, `getUnrecognizedExamples()` (at most 5), `getAdviceEvidence()` (at most 10 lines per advice id), `getMinUptime()` and `getMaxUptime()` (both 0 when no uptime decoration is present).
- `GcEvent` exposes `getEventId()`, `getCollector()`, `getKind()`, `getCause()`, `getBeforeMb()`, `getAfterMb()`, `getHeapMb()`, `getDurationMs()` and `getUptimeSeconds()` (null when no uptime decoration is present). `Collector` is `G1`, `Z`, `PARALLEL` or `UNKNOWN`. `Kind` is `YOUNG`, `FULL`, `ZGC_PAUSE_MARK_START`, `ZGC_PAUSE_MARK_END`, `ZGC_PAUSE_RELOCATE_START` or `OTHER`.
- `GcSummary.compute(events, minUptime, maxUptime)` returns `pauseCount`, `totalPauseMs`, `p50PauseMs`, `p99PauseMs`, `maxPauseMs`, `allocationRateMbPerSec` and `nonPauseFraction`. Non-pause fraction is 0 when either uptime is null or max is not greater than min. Allocation rate is 0 when no consecutive events have usable uptime and heap values.
- `Advisor.advise(events, evidence)` returns `Advice` objects with `id()`, `text()` and `evidence()`. `full-gc` is produced when a `FULL` event exists; `evacuation-failure` when a cause contains `To-space exhausted`; `zgc-stall` when a cause contains `Allocation Stall`; `possible-leak` when there are at least 5 `FULL` events with positive after-heap and the last five after-heap sizes are strictly increasing. Evidence for `possible-leak` is the log lines of the last five `FULL` events. None of the advice texts names a JVM flag.
- `GcLogException` extends `IllegalArgumentException`. `BlankInputException` extends `GcLogException` with message `input line is blank`; the parser skips blank lines rather than throwing it. `Text.stripBrackets(String)` removes outer square brackets and trims, throwing `GcLogException` for invalid decoration.
- `Main.run(args, out, err)` returns exit code 0 on success, 1 when `--max-pause-ms` is exceeded (nothing is printed), and 2 for usage, argument, file, parse or no-event errors. `--json` prints JSON; the default is text. Errors go to `err` with prefix `error:`.

## How to verify

Run all tests:

```bash
mvn test
```

The tests are in `src/test/java/io/github/trysac/gc_log_analyzer`. They include unit tests, in-process CLI tests, a separate-process CLI test using `ProcessBuilder` against `src/test/resources/fixtures/real-jvm-g1.log`, and a streaming test with 300,000 generated lines.

To regenerate the real-JVM fixture, run a JDK 9+ program with `-Xlog:gc*:file=<path>:uptime,level,tags`. The committed fixture was produced with JDK 25, `-Xms512m -Xmx512m -XX:+UseG1GC` and a program that keeps about 200 MB live.

## Percentile rule

P50 and P99 use the nearest-rank method: for sorted pause durations of length `n`, the p-th percentile is the value at index `max(0, min(ceil(p/100 * n) - 1, n - 1))`. For durations 1, 2, 3, 4 and 100 ms, p50 is 3 ms, p99 is 100 ms and the total is 110 ms. The non-pause fraction is `1 - totalPauseMs / ((maxUptime - minUptime) * 1000)`; 110 ms of pauses in 11 s gives 99.0%.

## Tested collectors

G1 is covered by `src/test/resources/fixtures/real-jvm-g1.log`, captured from a real JVM started with `-Xlog:gc*`. `src/test/resources/fixtures/written-g1.log` is hand-written with round numbers and is used only for parser shape tests, not as evidence of real JVM output. ZGC and Parallel are covered by written fixtures in `GcLogParserTest`. A log without a `Using ...` line is reported as `UNKNOWN` and still produces pause figures.

## License

MIT
