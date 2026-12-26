# Project

## Objective

GC Log Analyzer reads unified JVM garbage collection logs (JDK 9+) and computes the figures that matter: pause count, total pause time, P50/P99/max pause, allocation rate and non-pause fraction. It gives tuning advice only when lines of the log support it.

## Scope

- Parse unified JVM GC logs from G1, ZGC and Parallel collectors, including optional decorations such as uptime and ISO date and padded tags.
- Parse `Pause Young`, `Pause Full` and ZGC pauses `Pause Mark Start`, `Pause Mark End` and `Pause Relocate Start`; concurrent phases are counted as unrecognized lines rather than pauses.
- Compute summary statistics using nearest-rank percentiles.
- Produce advice with IDs `full-gc`, `evacuation-failure`, `zgc-stall` and `possible-leak`, with supporting log lines where the parser collected them.
- Provide a CLI (`io.github.trysac.gc_log_analyzer.Main`) with text and JSON output and exit codes 0, 1 and 2.

## Out of scope

- Logs from before JDK 9.
- Charts or graphical output.
- Shenandoah and other collectors not listed above.
- Changing JVM flags or executing any action on the JVM being analyzed.

## License

MIT

## Contributing

Open an issue or pull request on GitHub.

## Contact

Open an issue on GitHub.
