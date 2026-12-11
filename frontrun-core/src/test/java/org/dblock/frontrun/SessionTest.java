package org.dblock.frontrun;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SessionTest {
  private static final String SHOP =
      """
      package shop;

      public class Shop {
        int a() {
          return 1;
        }

        int b() {
          return 2;
        }
      }
      """;
  private static final TestRef A = new TestRef("ShopTest#a", "shop.ShopTest");
  private static final TestRef B = new TestRef("ShopTest#b", "shop.ShopTest");
  private static final TestRef C = new TestRef("ShopTest#c", "shop.ShopTest");
  private static final List<TestRef> ALL = List.of(A, B, C);

  @TempDir Path root;
  private final ByteArrayOutputStream log = new ByteArrayOutputStream();
  private final PrintStream out = new PrintStream(log, true, StandardCharsets.UTF_8);
  private int shop;

  private void git(String... arguments) throws IOException {
    Git.run(root, arguments);
  }

  private void write(String path, String content) throws IOException {
    Path file = root.resolve(path);
    Files.createDirectories(file.getParent());
    Files.writeString(file, content);
  }

  @BeforeEach
  void repository() throws IOException {
    git("init", "-q", "-b", "master");
    git("config", "user.email", "test@example.com");
    git("config", "user.name", "Test");
    git("config", "commit.gpgsign", "false");
    // Git starts background maintenance after a commit, which can still hold a lock when the
    // temporary directory is deleted.
    git("config", "maintenance.auto", "false");
    git("config", "gc.auto", "0");
    write("pom.xml", "<project/>\n");
    write(".gitignore", "target/\n");
    write("src/main/java/shop/Shop.java", SHOP);
    git("add", "-A");
    git("commit", "-q", "-m", "Baseline.");
    shop = ClassRegistry.idOf("shop/Shop", "Shop.java");
    for (int line : new int[] {5, 9}) {
      ClassRegistry.addLine(shop, line);
    }
  }

  private Session start(String only) {
    return Session.start(root, new Settings(null, only, true), out);
  }

  private void run(Session session, TestRef test, boolean failed, int... lines) {
    Session.Running running = session.begin(test);
    for (int line : lines) {
      Probes.hit(shop, line);
    }
    running.finish(failed);
  }

  private void recordFullRun() {
    Session session = start(null);
    run(session, A, false, 5);
    run(session, B, false, 9);
    run(session, C, false);
    session.finish(true);
  }

  /**
   * Asserts the same tests, in any order, for tests of one tier, which sort by their real
   * durations.
   */
  private static void assertSameTests(List<TestRef> actual) {
    assertEquals(ALL.size(), actual.size());
    assertEquals(Set.copyOf(ALL), Set.copyOf(actual));
  }

  private String log() {
    return log.toString(StandardCharsets.UTF_8).replace("\r\n", "\n");
  }

  private void changeLineOfB() throws IOException {
    write("src/main/java/shop/Shop.java", SHOP.replace("return 2;", "return 3;"));
  }

  @Test
  void keepsTheFrameworkOrderWithoutData() {
    Session session = start(null);
    assertEquals(ALL, session.arrange(ALL));
    assertEquals("", log());
  }

  @Test
  void runsEveryTestWhenThereIsNoBaselineAndOnlyIsSet() {
    assertEquals(ALL, start("likely").arrange(ALL));
    assertEquals("frontrun: There is no usable baseline, so every test runs.\n", log());
  }

  @Test
  void aFullPassingRunOnACleanTreeSavesTheMapAndTheBaseline() {
    recordFullRun();
    Path data = root.resolve("target/frontrun");
    assertTrue(Files.exists(data.resolve("coverage.json.gz")));
    assertTrue(Files.exists(data.resolve("baseline.json")));
    assertTrue(Files.exists(data.resolve("history.json")));
  }

  @Test
  void ordersTheTestsThatCoverAChangedLineFirst() throws IOException {
    recordFullRun();
    changeLineOfB();
    List<TestRef> ordered = start(null).arrange(ALL);
    assertEquals(B, ordered.get(0));
    assertSameTests(ordered);
  }

  @Test
  void selectsOnlyTheAffectedTests() throws IOException {
    recordFullRun();
    changeLineOfB();
    assertEquals(List.of(B), start("affected").arrange(ALL));
    assertEquals("frontrun: Running 1 of 3 tests.\n", log());
  }

  @Test
  void aTestThatFailedRecentlyIsLikelyButNotAffected() throws IOException {
    recordFullRun();
    Session partial = start(null);
    run(partial, C, true);
    partial.finish(false);
    changeLineOfB();
    assertEquals(List.of(B, C, A), start(null).arrange(ALL));
    assertEquals(List.of(B, C), start("likely").arrange(ALL));
    assertEquals(List.of(B), start("affected").arrange(ALL));
  }

  @Test
  void aPartialRunUpdatesTheHistoryButNotTheMap() throws IOException {
    recordFullRun();
    Path map = root.resolve("target/frontrun/coverage.json.gz");
    byte[] before = Files.readAllBytes(map);
    Session partial = start(null);
    run(partial, A, false, 5, 9);
    partial.finish(false);
    assertEquals(before.length, Files.readAllBytes(map).length);
    assertTrue(
        Files.readString(root.resolve("target/frontrun/history.json")).contains("ShopTest#a"));
  }

  @Test
  void aFailingRunDoesNotReplaceTheMap() throws IOException {
    Session session = start(null);
    run(session, A, true, 5);
    session.finish(true);
    assertFalse(Files.exists(root.resolve("target/frontrun/coverage.json.gz")));
    assertTrue(Files.exists(root.resolve("target/frontrun/history.json")));
  }

  @Test
  void aRunWithUncommittedChangesDoesNotReplaceTheMap() throws IOException {
    changeLineOfB();
    Session session = start(null);
    run(session, A, false, 5);
    session.finish(true);
    assertFalse(Files.exists(root.resolve("target/frontrun/coverage.json.gz")));
  }

  @Test
  void aRunDuringWhichHeadMovedDoesNotReplaceTheMap() throws IOException {
    Session session = start(null);
    run(session, A, false, 5);
    write("src/main/java/shop/Other.txt", "x\n");
    git("add", "-A");
    git("commit", "-q", "-m", "Move HEAD.");
    session.finish(true);
    assertFalse(Files.exists(root.resolve("target/frontrun/coverage.json.gz")));
  }

  @Test
  void aChangeThatCannotBeConnectedToTestsRunsEveryTest() throws IOException {
    recordFullRun();
    write("data.txt", "x\n");
    assertSameTests(start("likely").arrange(ALL));
    assertEquals("frontrun: Running every test: data.txt is not a Java or Kotlin file.\n", log());
  }

  @Test
  void anUnknownOnlyValueRunsEveryTest() throws IOException {
    recordFullRun();
    assertSameTests(start("everything").arrange(ALL));
    assertEquals(
        "frontrun: FRONTRUN_ONLY must be likely or affected, so every test runs.\n", log());
  }

  @Test
  void aMissingBaselineCommitMeansNoUsableBaseline() throws IOException {
    recordFullRun();
    Files.writeString(
        root.resolve("target/frontrun/baseline.json"),
        "{\"format\":1,\"commit\":\"0000000000000000000000000000000000000000\"}");
    assertSameTests(start("likely").arrange(ALL));
    assertTrue(log().contains("There is no usable baseline, so every test runs."));
  }

  @Test
  void corruptDataWarnsAndKeepsTheFrameworkOrder() throws IOException {
    recordFullRun();
    Files.writeString(root.resolve("target/frontrun/coverage.json.gz"), "not gzip");
    Files.writeString(root.resolve("target/frontrun/history.json"), "{not json");
    assertEquals(ALL, start(null).arrange(ALL));
    assertTrue(log().contains("frontrun: The history cannot be read, so it is ignored: "));
    assertTrue(
        log()
            .contains(
                "frontrun: The coverage data cannot be used, so the default order is kept: "));
  }

  @Test
  void recordingCanBeTurnedOff() {
    Session session = Session.start(root, new Settings(null, null, false), out);
    Session.Running running = session.begin(A);
    Probes.hit(shop, 5);
    running.finish(false);
    session.finish(true);
    assertFalse(Files.exists(root.resolve("target/frontrun/coverage.json.gz")));
    assertTrue(Files.exists(root.resolve("target/frontrun/history.json")));
  }

  @Test
  void aFolderThatIsNotARepositoryTurnsFrontrunOff(@TempDir Path elsewhere) {
    Session session = Session.start(elsewhere, new Settings(null, "likely", true), out);
    assertEquals(ALL, session.arrange(ALL));
    session.begin(A).finish(false);
    session.finish(true);
    assertTrue(log().startsWith("frontrun: Frontrun is off for this run: "));
    assertFalse(Files.exists(elsewhere.resolve("build")));
  }

  @Test
  void aDataFolderOutsideTheRepositoryNeedsNoExclusion(@TempDir Path data) throws IOException {
    Session session = Session.start(root, new Settings(data.toString(), null, true), out);
    run(session, A, false, 5);
    session.finish(true);
    assertTrue(Files.exists(data.resolve("coverage.json.gz")));
  }

  @Test
  void startsWithTheEnvironmentsSettings() {
    Session session = Session.start(root);
    assertEquals(ALL, session.arrange(ALL));
  }

  @Test
  void warnsWhenTheResultsCannotBeSaved() throws IOException {
    Path blocker = root.resolve("blocker");
    Files.writeString(blocker, "a file, not a folder");
    Session session = Session.start(root, new Settings(blocker.toString(), null, true), out);
    run(session, A, false, 5);
    session.finish(true);
    assertTrue(log().contains("frontrun: The results could not be saved: "));
  }

  @Test
  void fetchesTheBaselineCommitWhenAShallowCloneLacksIt(@TempDir Path parent) throws IOException {
    git("config", "uploadpack.allowAnySHA1InWant", "true");
    recordFullRun();
    String baseline = Git.run(root, "rev-parse", "HEAD").strip();
    write("src/main/java/shop/Shop.java", SHOP.replace("return 2;", "return 3;"));
    git("commit", "-q", "-am", "Change B.");
    Path clone = parent.resolve("clone");
    Git.run(parent, "clone", "-q", "--depth=1", root.toUri().toString(), clone.toString());
    Git.run(clone, "config", "user.email", "test@example.com");
    Path data = clone.resolve("target/frontrun");
    Files.createDirectories(data);
    Files.copy(root.resolve("target/frontrun/coverage.json.gz"), data.resolve("coverage.json.gz"));
    Files.writeString(
        data.resolve("baseline.json"), "{\"format\":1,\"commit\":\"" + baseline + "\"}");
    Session session = Session.start(clone, new Settings(null, "affected", true), out);
    assertEquals(List.of(B), session.arrange(ALL));
  }

  @Test
  void aSessionThatIsNotEnabledDoesNothing() throws IOException {
    Session session = Session.start(root, new Settings(null, "likely", true, false), out);
    assertFalse(session.isEnabled());
    assertEquals(ALL, session.arrange(ALL));
    session.begin(A).finish(false);
    session.beginGroup().finish(ALL);
    session.finish(true);
    assertEquals("", log());
    assertFalse(Files.exists(root.resolve("target")));
  }

  @Test
  void aFailureOutsideATestKeepsTheMapFromBeingReplaced() {
    Session session = start(null);
    run(session, A, false, 5);
    session.markFailed();
    session.finish(true);
    assertFalse(Files.exists(root.resolve("target/frontrun/coverage.json.gz")));
  }

  @Test
  void sharedSetupCountsTowardEveryTestOfTheGroupThatRan() throws IOException {
    Session session = start(null);
    Session.Group group = session.beginGroup();
    Probes.hit(shop, 9);
    run(session, A, false, 5);
    run(session, B, false);
    run(session, C, false);
    group.finish(List.of(A, B));
    session.finish(true);
    changeLineOfB();
    List<TestRef> selected = start("affected").arrange(ALL);
    assertEquals(Set.of(A, B), Set.copyOf(selected));
    assertEquals(2, selected.size());
  }

  @Test
  void aTestWithNoDataCountsAsAffected() throws IOException {
    recordFullRun();
    changeLineOfB();
    TestRef added = new TestRef("ShopTest#new", "shop.ShopTest");
    Session session = start("affected");
    assertEquals(List.of(B, added), session.arrange(List.of(A, B, C, added)));
    assertTrue(session.isSelected(added));
    assertFalse(session.isSelected(A));
  }

  @Test
  void ranksATestByItsTierAndAGroupByItsBestTest() throws IOException {
    recordFullRun();
    changeLineOfB();
    Session session = start(null);
    assertTrue(session.rank(B) < session.rank(A));
    assertEquals(session.rank(B), session.rank(List.of(A, B)));
    assertEquals(Long.MAX_VALUE, session.rank(List.<TestRef>of()));
    session.report(1, 3);
    assertTrue(log().isEmpty());
  }

  @Test
  void sameKeyRunsMergeTheirLinesAndFailures() throws IOException {
    Session session = start(null);
    run(session, A, false, 5);
    run(session, A, true, 9);
    session.finish(true);
    assertFalse(Files.exists(root.resolve("target/frontrun/coverage.json.gz")));
    assertTrue(Files.readString(root.resolve("target/frontrun/history.json")).contains("true"));
  }
}
