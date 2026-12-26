package io.github.trysac.gc_log_analyzer;

/** Base exception for GC log analysis errors. */
public class GcLogException extends IllegalArgumentException {
  private static final long serialVersionUID = 1L;

  /**
   * Creates an exception with a message.
   *
   * @param message the error message
   */
  public GcLogException(String message) {
    super(message);
  }

  /**
   * Creates an exception with a message and cause.
   *
   * @param message the error message
   * @param cause the underlying cause
   */
  public GcLogException(String message, Throwable cause) {
    super(message, cause);
  }
}
