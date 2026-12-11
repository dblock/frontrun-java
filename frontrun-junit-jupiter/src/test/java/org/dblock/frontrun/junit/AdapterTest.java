package org.dblock.frontrun.junit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.platform.engine.discovery.DiscoverySelectors.selectClass;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.dblock.frontrun.Session;
import org.dblock.frontrun.Settings;
import org.dblock.frontrun.TestRef;
import org.dblock.frontrun.junit.fixture.Alpha;
import org.dblock.frontrun.junit.fixture.Beta;
import org.dblock.frontrun.junit.fixture.Delta;
import org.dblock.frontrun.junit.fixture.Epsilon;
import org.dblock.frontrun.junit.fixture.Eta;
import org.dblock.frontrun.junit.fixture.Events;
import org.dblock.frontrun.junit.fixture.Gamma;
import org.dblock.frontrun.junit.fixture.Theta;
import org.dblock.frontrun.junit.fixture.Zeta;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.platform.engine.support.descriptor.MethodSource;
import org.junit.platform.launcher.LauncherDiscoveryRequest;
import org.junit.platform.launcher.LauncherSession;
import org.junit.platform.launcher.core.LauncherConfig;
import org.junit.platform.launcher.core.LauncherDiscoveryRequestBuilder;
import org.junit.platform.launcher.core.LauncherFactory;

class AdapterTest {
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

  @TempDir Path root;
  private final ByteArrayOutputStream log = new ByteArrayOutputStream();
  private final PrintStream out = new PrintStream(log, true, StandardCharsets.UTF_8);

  private void git(String... arguments) throws IOException {
    org.dblock.frontrun.GitForTests.run(root, arguments);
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
    Files.writeString(root.resolve("pom.xml"), "<project/>\n");
    Files.writeString(root.resolve(".gitignore"), "target/\n");
    Path source = root.resolve("src/main/java/shop/Shop.java");
    Files.createDirectories(source.getParent());
    Files.writeString(source, SHOP);
    git("add", "-A");
    git("commit", "-q", "-m", "Baseline.");
    Events.RAN.clear();
  }

  @AfterEach
  void reset() {
    Frontrun.use(null);
    System.clearProperty(FrontrunSessionListener.CLASS_ORDER);
    System.clearProperty(FrontrunSessionListener.METHOD_ORDER);
  }

  private void launch(String only, Class<?>... classes) {
    Frontrun.use(Session.start(root, new Settings(null, only, true), out));
    LauncherConfig config =
        LauncherConfig.builder()
            .enableTestExecutionListenerAutoRegistration(false)
            .enableLauncherSessionListenerAutoRegistration(false)
            .enablePostDiscoveryFilterAutoRegistration(false)
            .addLauncherSessionListeners(new FrontrunSessionListener())
            .addTestExecutionListeners(new FrontrunExecutionListener())
            .addPostDiscoveryFilters(new FrontrunFilter())
            .build();
    try (LauncherSession session = LauncherFactory.openSession(config)) {
      LauncherDiscoveryRequestBuilder request = LauncherDiscoveryRequestBuilder.request();
      for (Class<?> type : classes) {
        request.selectors(selectClass(type));
      }
      LauncherDiscoveryRequest built = request.build();
      session.getLauncher().execute(built);
    }
  }

  private void recordFullRun() {
    launch(null, FIXTURES);
    assertTrue(
        Files.exists(root.resolve("target/frontrun/coverage.json.gz")),
        log.toString(StandardCharsets.UTF_8));
    Events.RAN.clear();
  }

  private void changeLineOfShopB() throws IOException {
    Path source = root.resolve("src/main/java/shop/Shop.java");
    Files.writeString(source, SHOP.replace("return 2;", "return 3;"));
  }

  @Test
  void recordsAFullRunAndRunsEveryTest() {
    launch(null, FIXTURES);
    assertEquals(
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
            "Delta#p2"),
        Set.copyOf(Events.RAN));
    assertEquals(11, Events.RAN.size());
    assertTrue(Files.exists(root.resolve("target/frontrun/coverage.json.gz")));
  }

  @Test
  void runsTheClassAndMethodThatCoverTheChangedLineFirst() throws IOException {
    recordFullRun();
    changeLineOfShopB();
    launch(null, FIXTURES);
    assertEquals("Beta#m4", Events.RAN.get(0));
    assertEquals(11, Events.RAN.size());
  }

  @Test
  void theDefaultOrderDoesNotPutTheAffectedTestFirst() {
    Frontrun.use(Session.start(root, new Settings(null, null, true, false), out));
    LauncherConfig plain =
        LauncherConfig.builder()
            .enableTestExecutionListenerAutoRegistration(false)
            .enableLauncherSessionListenerAutoRegistration(false)
            .enablePostDiscoveryFilterAutoRegistration(false)
            .build();
    LauncherDiscoveryRequestBuilder request = LauncherDiscoveryRequestBuilder.request();
    for (Class<?> type : FIXTURES) {
      request.selectors(selectClass(type));
    }
    LauncherFactory.create(plain).execute(request.build());
    assertFalse("Beta#m4".equals(Events.RAN.get(0)));
  }

  @Test
  void selectsOnlyTheTestsThatCoverTheChangedLine() throws IOException {
    recordFullRun();
    changeLineOfShopB();
    launch("affected", FIXTURES);
    assertEquals(Set.of("Beta#m4", "Gamma#five", "Gamma#six"), Set.copyOf(Events.RAN));
    assertTrue(
        log.toString(StandardCharsets.UTF_8).contains("frontrun: Running 3 of 10 tests."),
        log.toString(StandardCharsets.UTF_8));
  }

  @Test
  void aRunnerThatDiscoversAgainForEachClassStillReportsOnce() throws IOException {
    recordFullRun();
    changeLineOfShopB();
    launch("affected", FIXTURES);
    Frontrun.SEEN.clear();
    LauncherConfig config =
        LauncherConfig.builder()
            .enableTestExecutionListenerAutoRegistration(false)
            .enableLauncherSessionListenerAutoRegistration(false)
            .enablePostDiscoveryFilterAutoRegistration(false)
            .addTestExecutionListeners(new FrontrunExecutionListener())
            .addPostDiscoveryFilters(new FrontrunFilter())
            .build();
    for (Class<?> type : FIXTURES) {
      LauncherFactory.create(config)
          .execute(LauncherDiscoveryRequestBuilder.request().selectors(selectClass(type)).build());
    }
    String text = log.toString(StandardCharsets.UTF_8);
    assertEquals(1, text.split("Running 3 of 10 tests", -1).length - 1, text);
  }

  @Test
  void aParameterizedTestIsOneTestWhoseInvocationsMerge() throws IOException {
    recordFullRun();
    Path source = root.resolve("src/main/java/shop/Shop.java");
    Files.writeString(source, SHOP.replace("return 1;", "return 0;"));
    launch("affected", FIXTURES);
    assertEquals(Set.of("Alpha#one", "Delta#p1", "Delta#p2"), Set.copyOf(Events.RAN));
  }

  @Test
  void aFilteredRunLeavesTheMapAlone() {
    launch(null, Alpha.class);
    assertTrue(Files.exists(root.resolve("target/frontrun/history.json")));
    assertTrue(Files.exists(root.resolve("target/frontrun/coverage.json.gz")));
  }

  @Test
  void namesTestsTheSameWayFromTheClassAndFromThePlatformsSource() throws Exception {
    TestRef fromClass =
        Frontrun.testsOf(Alpha.class).stream()
            .filter(t -> t.key().contains("#one"))
            .findFirst()
            .orElseThrow();
    TestRef fromSource = Frontrun.ref(MethodSource.from(Alpha.class.getDeclaredMethod("one")));
    assertEquals(fromSource, fromClass);
    assertEquals("org.dblock.frontrun.junit.fixture.Alpha#one()", fromClass.key());
    TestRef parameterized = Frontrun.testsOf(Delta.class).get(0);
    assertEquals(
        parameterized,
        Frontrun.ref(MethodSource.from(Delta.class.getDeclaredMethod("p", int.class))));
    assertEquals("org.dblock.frontrun.junit.fixture.Delta#p(int)", parameterized.key());
  }

  @Test
  void findsTheTestsOfNestedClasses() {
    List<String> keys = new ArrayList<>();
    Frontrun.testsOf(Epsilon.class).forEach(t -> keys.add(t.key()));
    assertEquals(
        Set.of(
            "org.dblock.frontrun.junit.fixture.Epsilon#outer()",
            "org.dblock.frontrun.junit.fixture.Epsilon$Inner#inner()"),
        Set.copyOf(keys));
  }

  @Test
  void theSessionListenerSetsTheOrderersUnlessTheProjectChoseOne() {
    launch(null, Alpha.class);
    assertEquals(
        FrontrunClassOrderer.class.getName(),
        System.getProperty(FrontrunSessionListener.CLASS_ORDER));
    assertEquals(
        FrontrunMethodOrderer.class.getName(),
        System.getProperty(FrontrunSessionListener.METHOD_ORDER));
    System.setProperty(FrontrunSessionListener.CLASS_ORDER, "example.Mine");
    launch(null, Alpha.class);
    assertEquals("example.Mine", System.getProperty(FrontrunSessionListener.CLASS_ORDER));
  }

  @Test
  void theSessionListenerLeavesAnOrdererFromJunitPlatformPropertiesAlone(@TempDir Path classes)
      throws Exception {
    Files.writeString(
        classes.resolve("junit-platform.properties"),
        FrontrunSessionListener.METHOD_ORDER + "=example.Mine\n");
    ClassLoader before = Thread.currentThread().getContextClassLoader();
    try (URLClassLoader loader = new URLClassLoader(new URL[] {classes.toUri().toURL()}, before)) {
      Thread.currentThread().setContextClassLoader(loader);
      launch(null, Alpha.class);
    } finally {
      Thread.currentThread().setContextClassLoader(before);
    }
    assertEquals(
        FrontrunClassOrderer.class.getName(),
        System.getProperty(FrontrunSessionListener.CLASS_ORDER));
    assertEquals(null, System.getProperty(FrontrunSessionListener.METHOD_ORDER));
  }

  @Test
  void aDisabledSessionChangesNothing() {
    Frontrun.use(Session.start(root, new Settings(null, "likely", true, false), out));
    LauncherConfig config =
        LauncherConfig.builder()
            .enableTestExecutionListenerAutoRegistration(false)
            .enableLauncherSessionListenerAutoRegistration(false)
            .enablePostDiscoveryFilterAutoRegistration(false)
            .addLauncherSessionListeners(new FrontrunSessionListener())
            .addTestExecutionListeners(new FrontrunExecutionListener())
            .addPostDiscoveryFilters(new FrontrunFilter())
            .build();
    try (LauncherSession session = LauncherFactory.openSession(config)) {
      session
          .getLauncher()
          .execute(
              LauncherDiscoveryRequestBuilder.request()
                  .selectors(selectClass(Alpha.class))
                  .build());
    }
    assertEquals(2, Events.RAN.size());
    assertEquals(null, System.getProperty(FrontrunSessionListener.CLASS_ORDER));
    assertFalse(Files.exists(root.resolve("target")));
  }

  @Test
  void aFailingTestKeepsTheMapFromBeingReplacedButIsRemembered() throws IOException {
    launch(null, Alpha.class, Zeta.class);
    assertFalse(Files.exists(root.resolve("target/frontrun/coverage.json.gz")));
    assertTrue(
        Files.readString(root.resolve("target/frontrun/history.json")).contains("Zeta#fails()"));
  }

  @Test
  void aFailingOneTimeSetupKeepsTheMapFromBeingReplaced() {
    launch(null, Alpha.class, Eta.class);
    assertFalse(Files.exists(root.resolve("target/frontrun/coverage.json.gz")));
  }

  @Test
  void theLinesOfDynamicTestsCountTowardTheirFactory() throws IOException {
    launch(null, Theta.class);
    Path map = root.resolve("target/frontrun/coverage.json.gz");
    String json;
    try (java.util.zip.GZIPInputStream in =
        new java.util.zip.GZIPInputStream(Files.newInputStream(map))) {
      json = new String(in.readAllBytes(), StandardCharsets.UTF_8);
    }
    assertTrue(json.contains("Theta#dynamic()"), json);
    assertTrue(json.contains("\"shop/Shop.java\":[9]"), json);
  }

  @Test
  void theOrderersDoNothingWhenFrontrunIsNotEnabled() {
    Frontrun.use(Session.start(root, new Settings(null, null, true, false), out));
    LauncherConfig plain =
        LauncherConfig.builder()
            .enableTestExecutionListenerAutoRegistration(false)
            .enableLauncherSessionListenerAutoRegistration(false)
            .enablePostDiscoveryFilterAutoRegistration(false)
            .build();
    LauncherDiscoveryRequestBuilder request =
        LauncherDiscoveryRequestBuilder.request()
            .configurationParameter(
                FrontrunSessionListener.CLASS_ORDER, FrontrunClassOrderer.class.getName())
            .configurationParameter(
                FrontrunSessionListener.METHOD_ORDER, FrontrunMethodOrderer.class.getName());
    for (Class<?> type : FIXTURES) {
      request.selectors(selectClass(type));
    }
    LauncherFactory.create(plain).execute(request.build());
    assertEquals(11, Events.RAN.size());
  }
}
