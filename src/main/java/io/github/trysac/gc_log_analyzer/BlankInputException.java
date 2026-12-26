package io.github.trysac.gc_log_analyzer;

/** Thrown when an input line is blank after trimming. */
public final class BlankInputException extends GcLogException {
  private static final long serialVersionUID = 1L;

  /** Creates the exception. */
  public BlankInputException() {
    super("input line is blank");
  }
}
