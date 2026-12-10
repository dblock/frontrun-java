package org.dblock.frontrun;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ConfigTest {
  @TempDir Path root;
  private final List<String> warnings = new ArrayList<>();

  private Config load(String json) throws IOException {
    Files.writeString(root.resolve("frontrun.json"), json);
    return Config.load(root, warnings::add);
  }

  @Test
  void usesDefaultsWithoutAFile() {
    assertEquals(Config.defaults(), Config.load(root, warnings::add));
    assertTrue(warnings.isEmpty());
  }

  @Test
  void readsPathsAndRecent() throws IOException {
    Config config = load("{\"ignore\": [\"docs/**\"], \"fullRun\": [\"conf/**\"], \"recent\": 3}");
    assertEquals(new Config(List.of("docs/**"), List.of("conf/**"), 3), config);
  }

  @Test
  void usesDefaultsForMissingKeysAndAnEmptyFile() throws IOException {
    assertEquals(Config.defaults(), load("{}"));
    assertEquals(Config.defaults(), load(""));
    assertTrue(warnings.isEmpty());
  }

  @Test
  void warnsAndFallsBackWhenRecentIsTooSmall() throws IOException {
    assertEquals(1, load("{\"recent\": 0}").recent());
    assertEquals("frontrun.json: recent must be at least 1, so it is ignored.", warnings.get(0));
  }

  @Test
  void warnsAndUsesDefaultsForInvalidJson() throws IOException {
    assertEquals(Config.defaults(), load("{not json"));
    assertTrue(
        warnings.get(0).startsWith("frontrun.json cannot be read, so the defaults are used: "));
  }
}
