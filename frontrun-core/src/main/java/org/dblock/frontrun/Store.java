package org.dblock.frontrun;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.Map;
import java.util.SortedSet;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/** Reads and writes Frontrun's data folder: the baseline, the coverage map, and the history. */
final class Store {
  static final int FORMAT = 1;

  /** Gson writes many small pieces, so they are gathered before they are compressed. */
  private static final int BUFFER = 1 << 16;

  /** The commit the coverage map was recorded at. */
  record Baseline(int format, String commit, String recordedAt) {}

  private record CoverageFile(
      int format,
      Map<String, Map<String, SortedSet<Integer>>> tests,
      Map<String, SortedSet<Integer>> executable) {}

  private record HistoryFile(int format, Map<String, History.Entry> tests) {}

  private final Path dir;
  private final Gson gson = new Gson();

  Store(Path dir) {
    this.dir = dir;
  }

  /** Returns the data folder: the setting, or {@code target/frontrun} or {@code build/frontrun}. */
  static Path directory(Path projectDir, String setting) {
    if (setting != null) {
      return projectDir.resolve(setting).normalize();
    }
    boolean maven = Files.exists(projectDir.resolve("pom.xml"));
    return projectDir.resolve(maven ? "target" : "build").resolve("frontrun");
  }

  Path dir() {
    return dir;
  }

  /** Returns the baseline, or null when there is none or it is from another data format. */
  Baseline loadBaseline() throws IOException {
    Baseline baseline = read("baseline.json", Baseline.class, false);
    return baseline != null && baseline.format() == FORMAT ? baseline : null;
  }

  /** Returns the coverage map, or null when there is none or it is from another data format. */
  CoverageMap loadCoverage() throws IOException {
    CoverageFile file = read("coverage.json.gz", CoverageFile.class, true);
    return file != null && file.format() == FORMAT
        ? new CoverageMap(file.tests(), file.executable())
        : null;
  }

  /** Returns the history, which is empty when there is none or it is from another data format. */
  History loadHistory() throws IOException {
    HistoryFile file = read("history.json", HistoryFile.class, false);
    return file != null && file.format() == FORMAT && file.tests() != null
        ? new History(file.tests())
        : new History(Map.of());
  }

  void saveBaseline(String commit) throws IOException {
    write("baseline.json", new Baseline(FORMAT, commit, Instant.now().toString()), false);
  }

  void saveCoverage(CoverageMap map) throws IOException {
    write("coverage.json.gz", new CoverageFile(FORMAT, map.tests(), map.executable()), true);
  }

  void saveHistory(History history) throws IOException {
    write("history.json", new HistoryFile(FORMAT, history.entries()), false);
  }

  private <T> T read(String name, Class<T> type, boolean gzip) throws IOException {
    Path file = dir.resolve(name);
    if (!Files.isRegularFile(file)) {
      return null;
    }
    try (Reader reader =
        new InputStreamReader(
            gzip ? new GZIPInputStream(Files.newInputStream(file)) : Files.newInputStream(file),
            StandardCharsets.UTF_8)) {
      return gson.fromJson(reader, type);
    } catch (JsonParseException e) {
      throw new IOException(name + " is not valid: " + e.getMessage(), e);
    }
  }

  private void write(String name, Object value, boolean gzip) throws IOException {
    Files.createDirectories(dir);
    Path temporary = Files.createTempFile(dir, name, ".tmp");
    try {
      try (Writer writer =
          new BufferedWriter(
              new OutputStreamWriter(
                  gzip
                      ? new GZIPOutputStream(Files.newOutputStream(temporary), BUFFER)
                      : Files.newOutputStream(temporary),
                  StandardCharsets.UTF_8),
              BUFFER)) {
        gson.toJson(value, writer);
      }
      Files.move(temporary, dir.resolve(name), StandardCopyOption.REPLACE_EXISTING);
    } finally {
      Files.deleteIfExists(temporary);
    }
  }
}
