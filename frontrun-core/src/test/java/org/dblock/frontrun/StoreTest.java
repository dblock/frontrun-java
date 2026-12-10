package org.dblock.frontrun;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.SortedSet;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class StoreTest {
  @TempDir Path dir;

  private static SortedSet<Integer> set(Integer... lines) {
    return new TreeSet<>(java.util.List.of(lines));
  }

  @Test
  void choosesTheDataFolderFromTheSettingOrTheBuildTool() throws IOException {
    assertEquals(dir.resolve("custom"), Store.directory(dir, "custom"));
    assertEquals(dir.resolve("build/frontrun"), Store.directory(dir, null));
    Files.writeString(dir.resolve("pom.xml"), "<project/>");
    assertEquals(dir.resolve("target/frontrun"), Store.directory(dir, null));
  }

  @Test
  void hasNothingToLoadFromAnEmptyFolder() throws IOException {
    Store store = new Store(dir.resolve("none"));
    assertNull(store.loadBaseline());
    assertNull(store.loadCoverage());
    assertTrue(store.loadHistory().entries().isEmpty());
  }

  @Test
  void roundTripsTheBaselineCoverageAndHistory() throws IOException {
    Store store = new Store(dir.resolve("data"));
    CoverageMap map =
        new CoverageMap(
            Map.of("A#a", Map.of("shop/Shop.java", set(5, 6))),
            Map.of("shop/Shop.java", set(5, 6, 9)));
    History history = new History(Map.of());
    history.add("A#a", true, 12);
    store.saveBaseline("abc");
    store.saveCoverage(map);
    store.saveHistory(history);
    assertEquals("abc", store.loadBaseline().commit());
    assertNotNull(store.loadBaseline().recordedAt());
    assertEquals(map, store.loadCoverage());
    assertEquals(history.entries(), store.loadHistory().entries());
    assertTrue(Files.exists(dir.resolve("data/coverage.json.gz")));
  }

  @Test
  void ignoresDataFromAnotherFormat() throws IOException {
    Store store = new Store(dir);
    Files.writeString(dir.resolve("baseline.json"), "{\"format\": 99, \"commit\": \"abc\"}");
    Files.writeString(dir.resolve("history.json"), "{\"format\": 99, \"tests\": {}}");
    assertNull(store.loadBaseline());
    assertTrue(store.loadHistory().entries().isEmpty());
  }

  @Test
  void failsOnCorruptData() throws IOException {
    Store store = new Store(dir);
    Files.writeString(dir.resolve("baseline.json"), "{not json");
    assertThrows(IOException.class, store::loadBaseline);
    Files.writeString(dir.resolve("coverage.json.gz"), "not gzip");
    assertThrows(IOException.class, store::loadCoverage);
  }

  @Test
  void ignoresACoverageFileFromAnotherFormat() throws IOException {
    Store store = new Store(dir);
    store.saveCoverage(new CoverageMap(Map.of(), Map.of()));
    assertEquals(new CoverageMap(Map.of(), Map.of()), store.loadCoverage());
  }
}
