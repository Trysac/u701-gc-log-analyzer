# Testing

Run all tests:

```bash
mvn test
```

Tests are in `src/test/java/io/github/trysac/gc_log_analyzer`. The fixture `src/test/resources/fixtures/real-jvm-g1.log` is a G1 log captured from a real JVM started with `-Xlog:gc*`. `written-g1.log` is hand-written and is used only for parser shape tests. Tests use no network and no remote service.

## Test files

- `GcLogParserTest.java`: parses a G1 young event (id, kind, cause, 24M->4M(256M), 3.456 ms, uptime 1.234s); parses an ISO date decoration with no uptime; parses padded `[gc,start    ]` tags; detects `Using G1` and `Using Parallel`; parses ZGC `Pause Mark Start`, `Pause Mark End` and `Pause Relocate Start`; counts concurrent phases as unrecognized; counts unrecognized lines and returns the first five examples; collects `full-gc` evidence; keeps the last five `FULL` lines as `possible-leak` evidence when the heap grows; does not count `[gc,start]` lines as unrecognized; throws `GcLogException` for a line of 10,001 characters.
- `GcSummaryTest.java`: checks nearest-rank P50/P99/max and total (durations 1, 2, 3, 4, 100 ms give 3 ms, 100 ms, 100 ms and 110 ms); checks the acceptance text figures including 110 ms and 99.0 % non-pause fraction; checks the non-pause formula; checks allocation rate 10.0 MB/s from 4 MB after one collection and 24 MB before the next two seconds later; checks zero allocation rate when uptime is missing.
- `AdvisorTest.java`: checks `full-gc`, `evacuation-failure`, `zgc-stall`, `possible-leak` for five strictly growing full-GC after-heap values, no `possible-leak` when one value does not grow, and no advice for a clean young-only log.
- `MainRunTest.java`: calls `Main.run` in-process with captured streams. Covers JSON with advice evidence and unrecognized examples; text output with advice and examples; `--max-pause-ms` within limit exits 0 and exceeded exits 1; argument errors exit 2 (no arguments, missing value, invalid value, unknown option, multiple log files, no log file); file errors exit 2 (no GC events, missing file, line over 10,000 characters); JSON with no advice has empty arrays; JSON escapes quotes and backslashes in unrecognized examples.
- `MainTest.java`: starts the built program as a separate process with `ProcessBuilder` (`java -cp <classpath> io.github.trysac.gc_log_analyzer.Main`). Covers JSON output, exit 1 when `--max-pause-ms` is exceeded with empty output, the no-advice message for a clean log, the real-JVM fixture `real-jvm-g1.log` (collector G1, 32 pauses, P50 0.853, P99 85.775, max 85.775) and exit 1 on `--max-pause-ms 50` for a 60 ms pause, exit 2 for no events, and exit 2 for a missing file.
- `StreamingTest.java`: parses 300,000 generated unrecognized lines through a `Reader` that counts characters read; asserts the unrecognized count is 300,000, only 5 examples are returned, and all characters are read.
- `ReadmeCommandsTest.java`: reads `README.md` and checks it contains `gc-log-analyzer gc.log --json`, `--max-pause-ms 50` and `-Xlog:gc*`.

There are no property-based tests or externally tagged conformance tests in the current test sources.
