# Security

## Defended

- The parser treats log files as untrusted text. It never executes code from the log.
- A line longer than 10,000 characters is rejected with `GcLogException`; the CLI reports `error: line exceeds maximum length of 10000` to stderr and exits 2.
- Parsing is streaming: the parser consumes a `Stream<String>` or `Reader` line by line and does not retain all raw lines. It retains at most 10 evidence lines per advice ID and the first 5 unrecognized lines.
- Empty lines are skipped. The parser closes the stream or reader it is given.
- The CLI makes no network calls and uses no external services. It reads the file path supplied on the command line with `Files.lines`.
- Errors are written to the supplied `PrintStream` (stderr for the CLI); `Main.run` returns 0, 1 or 2 as documented in the README.

## Not defended

- There is no limit on total input size, number of lines or number of parsed events; a large log can produce a large event list in memory. The only per-line limit is 10,000 characters.
- There is no timeout or resource limit for parsing.
- `Main.printJson` builds JSON by string concatenation and does not escape quotes, backslashes or control characters from log lines or cause text. Malicious log content can therefore produce invalid JSON.
- Unrecognized line examples and advice evidence are printed or emitted as-is; the tool does not redact secrets that appear in log content.
- The CLI reads any path passed as an argument; it does not restrict directories, symlinks or file permissions.
- There is no authentication, authorization or sandboxing. This is a local library and command-line tool.
