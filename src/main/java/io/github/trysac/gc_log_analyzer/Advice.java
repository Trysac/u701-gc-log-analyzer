package io.github.trysac.gc_log_analyzer;

import java.util.List;

/**
 * A tuning advice with supporting evidence from the log.
 *
 * @param id the advice identifier
 * @param text the human readable advice text
 * @param evidence the log lines that support the advice
 */
public record Advice(String id, String text, List<String> evidence) {}
