package org.dblock.frontrun;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.SortedSet;
import java.util.TreeSet;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ChangesTest {
  private static final String SHOP =
      """
      package shop;

      // Prices.
      public class Shop {
        int a() {
          return 1;
        }

        int b() {
          return 2;
        }
      }
      """;

  @TempDir Path root;
  private String baseline;

  private void write(String path, String content) throws IOException {
    Path file = root.resolve(path);
    Files.createDirectories(file.getParent());
    Files.writeString(file, content);
  }

  private void git(String... arguments) throws IOException {
    Git.run(root, arguments);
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
    write("src/main/java/shop/Shop.java", SHOP);
    write(
        "src/test/java/shop/ShopTest.java",
        "package shop;\n\nclass ShopTest {\n  void t() {}\n}\n");
    write("README.md", "# Shop\n");
    write("pom.xml", "<project/>\n");
    git("add", "-A");
    git("commit", "-q", "-m", "Baseline.");
    baseline = Git.run(root, "rev-parse", "HEAD").strip();
  }

  private Changes.Result analyze() throws IOException {
    return Changes.analyze(root, baseline, Changes.Rules.defaults());
  }

  private static SortedSet<Integer> set(Integer... lines) {
    return new TreeSet<>(List.of(lines));
  }

  @Test
  void hasNoChangesOnACleanTree() throws IOException {
    Changes.Result result = analyze();
    assertFalse(result.isFull());
    assertTrue(result.lines().isEmpty());
    assertTrue(result.changedTests().isEmpty());
  }

  @Test
  void ignoresCommentAndBlankOnlyChanges() throws IOException {
    write(
        "src/main/java/shop/Shop.java",
        SHOP.replace("// Prices.", "// Prices and more.\n\n/* x */"));
    assertTrue(analyze().lines().isEmpty());
  }

  @Test
  void reportsAChangedLineInBaselineNumbers() throws IOException {
    write("src/main/java/shop/Shop.java", SHOP.replace("return 2;", "return 3;"));
    assertEquals(set(10), analyze().lines().get("src/main/java/shop/Shop.java"));
  }

  @Test
  void keepsBaselineNumbersWhenEarlierLinesMoved() throws IOException {
    String edited =
        SHOP.replace("// Prices.", "// Prices.\n// More.\n// Docs.")
            .replace("return 2;", "return 3;");
    write("src/main/java/shop/Shop.java", edited);
    assertEquals(set(10), analyze().lines().get("src/main/java/shop/Shop.java"));
  }

  @Test
  void mapsAnInsertionOfCodeToTheLinesOnBothSides() throws IOException {
    write(
        "src/main/java/shop/Shop.java",
        SHOP.replace("  int b() {", "  int c() {\n    return 0;\n  }\n\n  int b() {"));
    assertEquals(set(8, 9), analyze().lines().get("src/main/java/shop/Shop.java"));
  }

  @Test
  void mapsCodeThatReplacesACommentToTheLinesAroundIt() throws IOException {
    write("src/main/java/shop/Shop.java", SHOP.replace("// Prices.", "int price = 1;"));
    assertEquals(set(2, 4), analyze().lines().get("src/main/java/shop/Shop.java"));
  }

  @Test
  void includesStagedUnstagedAndMultipleHunks() throws IOException {
    write("src/main/java/shop/Shop.java", SHOP.replace("return 1;", "return 5;"));
    git("add", "-A");
    write(
        "src/main/java/shop/Shop.java",
        SHOP.replace("return 1;", "return 5;").replace("return 2;", "return 6;"));
    assertEquals(set(6, 10), analyze().lines().get("src/main/java/shop/Shop.java"));
  }

  @Test
  void listsAChangedTestFileAndItsLines() throws IOException {
    write(
        "src/test/java/shop/ShopTest.java",
        "package shop;\n\nclass ShopTest {\n  void t() { int x = 1; }\n}\n");
    Changes.Result result = analyze();
    assertEquals(Set.of("src/test/java/shop/ShopTest.java"), result.changedTests());
    assertEquals(set(4), result.lines().get("src/test/java/shop/ShopTest.java"));
  }

  @Test
  void listsAnUntrackedTestFileButNotACommentChangeToATestFile() throws IOException {
    write("src/test/java/shop/NewTest.java", "package shop;\n\nclass NewTest {}\n");
    assertEquals(Set.of("src/test/java/shop/NewTest.java"), analyze().changedTests());
    write(
        "src/test/java/shop/ShopTest.java",
        "package shop;\n\n// Note.\nclass ShopTest {\n  void t() {}\n}\n");
    assertEquals(Set.of("src/test/java/shop/NewTest.java"), analyze().changedTests());
  }

  @Test
  void aStagedNewTestFileIsListed() throws IOException {
    write("src/test/java/shop/StagedTest.java", "package shop;\n\nclass StagedTest {}\n");
    git("add", "-A");
    assertEquals(Set.of("src/test/java/shop/StagedTest.java"), analyze().changedTests());
  }

  @Test
  void aNewSourceFileMeansAFullRun() throws IOException {
    write("src/main/java/shop/Cart.java", "package shop;\n\nclass Cart {}\n");
    Changes.Result result = analyze();
    assertTrue(result.isFull());
    assertEquals("src/main/java/shop/Cart.java is a new source file.", result.fullReason());
  }

  @Test
  void buildFilesAndResourcesMeanAFullRun() throws IOException {
    write("pom.xml", "<project>\n</project>\n");
    assertEquals("pom.xml always means a full run.", analyze().fullReason());
    git("checkout", "-q", "--", "pom.xml");
    write("src/main/resources/app.properties", "a=1\n");
    assertTrue(analyze().fullReason().endsWith("always means a full run."));
  }

  @Test
  void aFileThatIsNotJavaOrKotlinMeansAFullRun() throws IOException {
    write("data.txt", "x\n");
    assertEquals("data.txt is not a Java or Kotlin file.", analyze().fullReason());
  }

  @Test
  void documentationIsIgnoredByDefault() throws IOException {
    write("README.md", "# Shop\n\nMore.\n");
    write(".github/workflows/test.yml", "name: Test\n");
    assertFalse(analyze().isFull());
  }

  @Test
  void configurationAddsIgnoredAndFullRunPaths() throws IOException {
    write("data.txt", "x\n");
    Changes.Rules ignore = Changes.Rules.with(List.of("*.txt"), List.of());
    assertFalse(Changes.analyze(root, baseline, ignore).isFull());
    write("src/main/java/shop/Shop.java", SHOP.replace("return 2;", "return 3;"));
    Changes.Rules full = Changes.Rules.with(List.of("*.txt"), List.of("src/main/java/shop/**"));
    assertEquals(
        "src/main/java/shop/Shop.java always means a full run.",
        Changes.analyze(root, baseline, full).fullReason());
  }

  @Test
  void aDeletedFileReportsItsCodeLines() throws IOException {
    Files.delete(root.resolve("src/main/java/shop/Shop.java"));
    assertEquals(
        set(1, 4, 5, 6, 7, 9, 10, 11, 12), analyze().lines().get("src/main/java/shop/Shop.java"));
  }

  @Test
  void aKotlinFileUsesNestedComments() throws IOException {
    write("src/main/kotlin/Shop.kt", "/* a /* b */ c */\nfun f() = 1\n");
    git("add", "-A");
    git("commit", "-q", "-m", "Kotlin.");
    baseline = Git.run(root, "rev-parse", "HEAD").strip();
    write("src/main/kotlin/Shop.kt", "/* a /* b */ c */\n// New.\nfun f() = 1\n");
    assertTrue(analyze().lines().isEmpty());
    write("src/main/kotlin/Shop.kt", "/* a /* b */ c */\nfun f() = 2\n");
    assertEquals(set(2), analyze().lines().get("src/main/kotlin/Shop.kt"));
  }

  @Test
  void failsWithGitsMessageForAnUnknownBaseline() {
    IOException failure =
        assertThrows(
            IOException.class,
            () ->
                Changes.analyze(
                    root, "0000000000000000000000000000000000000000", Changes.Rules.defaults()));
    assertTrue(failure.getMessage().contains("failed"));
  }
}
