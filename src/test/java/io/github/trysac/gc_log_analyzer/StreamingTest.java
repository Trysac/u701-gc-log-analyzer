package io.github.trysac.gc_log_analyzer;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

/** Tests that the parser does not retain all input lines. */
class StreamingTest {

  @Test
  void readsLargeLogWithoutKeepingAllLines() {
    // Acceptance: a log of 300,000 generated lines is read as a stream.
    int totalLines = 300_000;
    StringBuilder sb = new StringBuilder();
    for (int i = 0; i < totalLines; i++) {
      sb.append("garbage line ").append(i).append('\n');
    }
    String content = sb.toString();
    AtomicInteger charsRead = new AtomicInteger();
    Reader countingReader =
        new Reader() {
          private final StringReader delegate = new StringReader(content);

          @Override
          public int read(char[] cbuf, int off, int len) throws IOException {
            int read = delegate.read(cbuf, off, len);
            if (read > 0) {
              charsRead.addAndGet(read);
            }
            return read;
          }

          @Override
          public void close() {
            delegate.close();
          }
        };
    GcLogParser.Result result = GcLogParser.parse(countingReader);
    assertEquals(totalLines, result.getUnrecognizedCount());
    assertEquals(5, result.getUnrecognizedExamples().size());
    assertEquals(content.length(), charsRead.get());
  }
}
