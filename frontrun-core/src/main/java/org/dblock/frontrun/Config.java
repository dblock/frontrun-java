package org.dblock.frontrun;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;

/**
 * The settings in {@code frontrun.json} at the project root.
 *
 * @param ignore paths whose changes never matter, such as documentation
 * @param fullRun paths whose changes always mean a full run
 * @param recent how many of a test's last runs count as recent
 */
public record Config(List<String> ignore, List<String> fullRun, int recent) {
  private record Raw(List<String> ignore, List<String> fullRun, Integer recent) {}

  /** The configuration when there is no file. */
  public static Config defaults() {
    return new Config(List.of(), List.of(), 1);
  }

  /** Reads {@code frontrun.json}, and warns and uses the defaults when it cannot be read. */
  public static Config load(Path root, Consumer<String> warn) {
    Path file = root.resolve("frontrun.json");
    if (!Files.isRegularFile(file)) {
      return defaults();
    }
    try {
      Raw raw = new Gson().fromJson(Files.readString(file, StandardCharsets.UTF_8), Raw.class);
      if (raw == null) {
        return defaults();
      }
      int recent = raw.recent() == null ? 1 : raw.recent();
      if (recent < 1) {
        warn.accept("frontrun.json: recent must be at least 1, so it is ignored.");
        recent = 1;
      }
      return new Config(
          raw.ignore() == null ? List.of() : raw.ignore(),
          raw.fullRun() == null ? List.of() : raw.fullRun(),
          recent);
    } catch (IOException | JsonParseException e) {
      warn.accept("frontrun.json cannot be read, so the defaults are used: " + e.getMessage());
      return defaults();
    }
  }
}
