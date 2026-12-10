package org.dblock.frontrun;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.SortedSet;
import java.util.TreeSet;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicReference;
import org.dblock.fixture.Shop;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class AgentTest {
  private static final Path SOURCE = Path.of("src/test/java/org/dblock/fixture/Shop.java");
  private static final String PATH = "org/dblock/fixture/Shop.java";

  @BeforeAll
  static void install() {
    Agent.install(Path.of("").toAbsolutePath());
  }

  private static SortedSet<Integer> linesMarked(String... markers) throws IOException {
    List<String> source = Files.readAllLines(SOURCE);
    SortedSet<Integer> lines = new TreeSet<>();
    for (int i = 0; i < source.size(); i++) {
      for (String marker : markers) {
        if (source.get(i).endsWith("// " + marker)) {
          lines.add(i + 1);
        }
      }
    }
    return lines;
  }

  @Test
  void recordsOnlyTheLinesTheTestRan() throws IOException {
    Recorder.Scope scope = Recorder.begin();
    new Shop().a();
    Map<String, SortedSet<Integer>> lines = scope.end();
    assertEquals(linesMarked("constructor", "a"), lines.get(PATH));
    assertFalse(lines.get(PATH).containsAll(linesMarked("never")));
  }

  @Test
  void creditsAHitWithNoCurrentTestToEveryRunningTest() throws Exception {
    Recorder.Scope scope = Recorder.begin();
    Thread other = new Thread(() -> new Shop().b());
    other.start();
    other.join();
    Map<String, SortedSet<Integer>> lines = scope.end();
    assertEquals(linesMarked("constructor", "b"), lines.get(PATH));
  }

  @Test
  void keepsHitsOfTestsOnDifferentThreadsApart() throws Exception {
    CountDownLatch bothRunning = new CountDownLatch(2);
    AtomicReference<Map<String, SortedSet<Integer>>> first = new AtomicReference<>();
    AtomicReference<Map<String, SortedSet<Integer>>> second = new AtomicReference<>();
    Thread one = scoped(bothRunning, first, true);
    Thread two = scoped(bothRunning, second, false);
    one.start();
    two.start();
    one.join();
    two.join();
    assertEquals(linesMarked("constructor", "a"), first.get().get(PATH));
    assertEquals(linesMarked("constructor", "b"), second.get().get(PATH));
  }

  private static Thread scoped(
      CountDownLatch bothRunning,
      AtomicReference<Map<String, SortedSet<Integer>>> result,
      boolean callA) {
    return new Thread(() -> {
      Recorder.Scope scope = Recorder.begin();
      bothRunning.countDown();
      try {
        bothRunning.await();
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
      }
      if (callA) {
        new Shop().a();
      } else {
        new Shop().b();
      }
      result.set(scope.end());
    });
  }

  @Test
  void installingTwiceIsHarmless() {
    assertDoesNotThrow(() -> Agent.install(Path.of("").toAbsolutePath()));
  }
}
