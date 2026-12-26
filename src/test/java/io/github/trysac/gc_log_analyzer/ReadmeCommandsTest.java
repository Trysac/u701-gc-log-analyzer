package io.github.trysac.gc_log_analyzer;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

/** Verifies the README exposes the documented commands and real-JVM flags. */
class ReadmeCommandsTest {

  @Test
  void readmeListsTheDocumentedCommands() throws IOException {
    String readme = Files.readString(Path.of("README.md"), StandardCharsets.UTF_8);
    assertTrue(readme.contains("gc-log-analyzer gc.log --json"));
    assertTrue(readme.contains("--max-pause-ms 50"));
    assertTrue(readme.contains("-Xlog:gc*"));
  }
}
