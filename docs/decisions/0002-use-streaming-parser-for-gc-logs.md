# Use streaming parser for GC logs

Status: accepted (generated, pending human review)

## Context

The tool must handle large log files (300,000+ lines) without excessive memory usage.

## Decision

Implement a streaming parser that processes lines one at a time and retains only evidence lines for advice.

## Consequences

Memory footprint is reduced; advice evidence is limited to a small number of lines per advice type. The parser cannot provide arbitrary line context for events.
