package org.dblock.frontrun.testng;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertFalse;
import static org.testng.Assert.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.Set;
import java.util.stream.Stream;
import org.dblock.frontrun.GitForTests;
import org.dblock.frontrun.Session;
import org.dblock.frontrun.Settings;
import org.dblock.frontrun.testng.fixture.Alpha;
import org.dblock.frontrun.testng.fixture.Beta;
import org.dblock.frontrun.testng.fixture.Delta;
import org.dblock.frontrun.testng.fixture.Eta;
import org.dblock.frontrun.testng.fixture.Events;
import org.dblock.frontrun.testng.fixture.Gamma;
import org.dblock.frontrun.testng.fixture.Kappa;
import org.dblock.frontrun.testng.fixture.Zeta;
import org.testng.TestNG;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

public class AdapterTest {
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
  private static final Class<?>[] FIXTURES = {Alpha.class, Beta.class, Gamma.class, Delta.class};

  private Path root;
  private final ByteArrayOutputStream log = new ByteArrayOutputStream();
  private final PrintStream out = new PrintStream(log, true, StandardCharsets.UTF_8);

  private void git(String... arguments) throws IOException {
    GitForTests.run(root, arguments);
  }

  @BeforeMethod
  public void repository() throws IOException {
    root = Files.createTempDirectory("frontrun-testng").toRealPath();
    log.reset();
    git("init", "-q", "-b", "master");
    git("config", "user.email", "test@example.com");
    git("config", "user.name", "Test");
    git("config", "commit.gpgsign", "false");
    // Git starts background maintenance after a commit, which can still hold a lock when the
    // temporary directory is deleted.
    git("config", "maintenance.auto", "false");
    git("config", "gc.auto", "0");
    Files.writeString(root.resolve("pom.xml"), "<project/>\n");
    Files.writeString(root.resolve(".gitignore"), "target/\n");
    Path source = root.resolve("src/main/java/shop/Shop.java");
    Files.createDirectories(source.getParent());
    Files.writeString(source, SHOP);
    git("add", "-A");
    git("commit", "-q", "-m", "Baseline.");
    Events.RAN.clear();
  }

  @AfterMethod(alwaysRun = true)
  public void reset() throws IOException {
    Frontrun.use(null);
    try (Stream<Path> paths = Files.walk(root)) {
      paths.sorted(Comparator.reverseOrder()).forEach(path -> path.toFile().delete());
    }
  }

  /** Runs TestNG in the process. The listener loads through META-INF/services, as for a user. */
  private void launch(String only, boolean enabled, Class<?>... classes) {
    Frontrun.use(Session.start(root, new Settings(null, only, true, enabled), out));
    TestNG testng = new TestNG(false);
    testng.setUseDefaultListeners(false);
    testng.setTestClasses(classes);
    testng.run();
  }

  private String log() {
    return log.toString(StandardCharsets.UTF_8).replace("\r\n", "\n");
  }

  private void recordFullRun() {
    launch(null, true, FIXTURES);
    assertTrue(Files.exists(root.resolve("target/frontrun/coverage.json.gz")), log());
    Events.RAN.clear();
  }

  private void changeShop(String from, String to) throws IOException {
    Files.writeString(root.resolve("src/main/java/shop/Shop.java"), SHOP.replace(from, to));
  }

  @Test
  public void recordsAFullRunAndRunsEveryTest() {
    launch(null, true, FIXTURES);
    assertEquals(Events.RAN.size(), 11);
    assertEquals(
        Set.copyOf(Events.RAN),
        Set.of(
            "Alpha#one",
            "Alpha#two",
            "Beta#m1",
            "Beta#m2",
            "Beta#m3",
            "Beta#m4",
            "Beta#m5",
            "Gamma#five",
            "Gamma#six",
            "Delta#p1",
            "Delta#p2"));
    assertTrue(Files.exists(root.resolve("target/frontrun/coverage.json.gz")));
  }

  @Test
  public void runsTheTestThatCoversTheChangedLineFirst() throws IOException {
    recordFullRun();
    changeShop("return 2;", "return 3;");
    launch(null, true, FIXTURES);
    assertEquals(Events.RAN.get(0), "Beta#m4");
    assertEquals(Events.RAN.size(), 11);
  }

  @Test
  public void theDefaultOrderDoesNotPutTheAffectedTestFirst() {
    launch(null, false, FIXTURES);
    assertFalse("Beta#m4".equals(Events.RAN.get(0)));
  }

  @Test
  public void selectsOnlyTheTestsThatCoverTheChangedLine() throws IOException {
    recordFullRun();
    changeShop("return 2;", "return 3;");
    launch("affected", true, FIXTURES);
    assertEquals(Set.copyOf(Events.RAN), Set.of("Beta#m4", "Gamma#five", "Gamma#six"));
    assertTrue(log().contains("frontrun: Running 3 of 10 tests."), log());
    assertEquals(log().split("Running 3 of 10 tests", -1).length - 1, 1);
  }

  @Test
  public void theInvocationsOfADataProviderMerge() throws IOException {
    recordFullRun();
    changeShop("return 1;", "return 0;");
    launch("affected", true, FIXTURES);
    assertEquals(Set.copyOf(Events.RAN), Set.of("Alpha#one", "Delta#p1", "Delta#p2"));
  }

  @Test
  public void aFailingTestKeepsTheMapFromBeingReplacedButIsRemembered() throws IOException {
    launch(null, true, Alpha.class, Zeta.class);
    assertFalse(Files.exists(root.resolve("target/frontrun/coverage.json.gz")));
    assertTrue(
        Files.readString(root.resolve("target/frontrun/history.json")).contains("Zeta#fails()"));
  }

  @Test
  public void aFailingConfigurationMethodKeepsTheMapFromBeingReplaced() {
    launch(null, true, Alpha.class, Eta.class);
    assertFalse(Files.exists(root.resolve("target/frontrun/coverage.json.gz")));
  }

  @Test
  public void aDisabledSessionChangesNothing() {
    launch("likely", false, FIXTURES);
    assertEquals(Events.RAN.size(), 11);
    assertFalse(Files.exists(root.resolve("target")));
    assertEquals(log(), "");
  }

  @Test
  public void aPriorityTheProjectSetStaysInEffect() throws IOException {
    launch(null, true, Alpha.class, Kappa.class);
    Events.RAN.clear();
    changeShop("return 2;", "return 3;");
    launch(null, true, Alpha.class, Kappa.class);
    assertTrue(
        Events.RAN.indexOf("Kappa#plain") < Events.RAN.indexOf("Kappa#explicit"),
        Events.RAN.toString());
  }
}
