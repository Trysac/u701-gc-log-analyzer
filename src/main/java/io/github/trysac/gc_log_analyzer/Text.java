package io.github.trysac.gc_log_analyzer;

import java.util.Objects;

/** Helpers for log line preprocessing. */
public final class Text {
  private Text() {}

  /**
   * Removes the outer square brackets from a decoration token and trims the content.
   *
   * @param decoration the bracketed token, e.g. "[1.234s]"
   * @return the content without brackets, trimmed
   * @throws GcLogException if the token does not start and end with brackets
   */
  public static String stripBrackets(String decoration) {
    Objects.requireNonNull(decoration, "decoration");
    if (decoration.length() < 2
        || decoration.charAt(0) != '['
        || decoration.charAt(decoration.length() - 1) != ']') {
      throw new GcLogException("invalid decoration: " + decoration);
    }
    return decoration.substring(1, decoration.length() - 1).trim();
  }
}
