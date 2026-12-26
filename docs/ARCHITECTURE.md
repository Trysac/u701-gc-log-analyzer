# Architecture

## Overview

The GC Log Analyzer is a Java library and CLI for parsing unified JVM logs. It follows a pipeline of parsing, statistics computation, and advice generation.

## Components

- `GcLogParser`: reads lines from a stream, checks for collector indicators, extracts decorations (uptime, ISO date, tags), and attempts to parse GC events. It enforces a maximum line length and does not retain raw lines except for evidence needed for advice. It collects unrecognized lines (first 5) and evidence for advice types.
- `GcEvent`: immutable representation of a single GC event with fields for event ID, collector, kind, cause, heap statistics, duration, and uptime.
- `GcSummary`: computes aggregate statistics from a list of events: total pause time, percentiles (nearest-rank), max pause, allocation rate, and non-pause fraction.
- `Advisor`: generates a list of `Advice` objects based on event types and causes. Advice includes an ID, human-readable text, and supporting log lines.
- `Main`: command-line entry point. Parses arguments, reads a log file, runs the pipeline, and outputs either text or JSON.

## Design decisions

- **Streaming-friendly parsing**: The parser processes lines one at a time and does not store all raw lines. Only lines that are evidence for advice are retained (up to a limit).
- **Nearest-rank percentile**: The README documents the percentile rule.
- **No global logging configuration**: The library does not configure any logging framework; it uses `System.err` for CLI errors.
- **Immutable data**: All public domain classes are immutable.

## Future work

- Support for Shenandoah and other collectors.
- Chart generation from summary data.
- More sophisticated advice based on allocation rate and pause distribution.
