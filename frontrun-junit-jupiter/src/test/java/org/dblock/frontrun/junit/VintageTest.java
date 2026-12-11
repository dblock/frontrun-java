package org.dblock.frontrun.junit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.platform.engine.discovery.DiscoverySelectors.selectClass;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import org.dblock.frontrun.GitForTests;
import org.dblock.frontrun.Session;
import org.dblock.frontrun.Settings;
import org.dblock.frontrun.junit.fixture.Events;
import org.dblock.frontrun.junit.fixture.Iota;
import org.dblock.frontrun.junit.fixture.Lambda;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.platform.launcher.LauncherSession;
import org.junit.platform.launcher.core.LauncherConfig;
import org.junit.platform.launcher.core.LauncherDiscoveryRequestBuilder;
import org.junit.platform.launcher.core.LauncherFactory;

/** JUnit 4 tests run by the Vintage engine get recording and selection from this module. */
class VintageTest {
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

  @TempDir Path root;
  private final ByteArrayOutputStream log = new ByteArrayOutputStream();
  private final PrintStream out = new PrintStream(log, true, StandardCharsets.UTF_8);

  @BeforeEach
  void repository() throws IOException {
    GitForTests.run(root, "init", "-q", "-b", "master");
    GitForTests.run(root, "config", "user.email", "test@example.com");
    GitForTests.run(root, "config", "user.name", "Test");
    GitForTests.run(root, "config", "commit.gpgsign", "false");
    // Git starts background maintenance after a commit, which can still hold a lock when the
    // temporary directory is deleted.
    GitForTests.run(root, "config", "maintenance.auto", "false");
    GitForTests.run(root, "config", "gc.auto", "0");
    Files.writeString(root.resolve("pom.xml"), "<project/>\n");
    Files.writeString(root.resolve(".gitignore"), "target/\n");
    Path source = root.resolve("src/main/java/shop/Shop.java");
    Files.createDirectories(source.getParent());
    Files.writeString(source, SHOP);
    GitForTests.run(root, "add", "-A");
    GitForTests.run(root, "commit", "-q", "-m", "Baseline.");
    Events.RAN.clear();
  }

  @AfterEach
  void reset() {
    Frontrun.use(null);
  }

  private void launch(String only) {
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
      session
          .getLauncher()
          .execute(
              LauncherDiscoveryRequestBuilder.request()
                  .selectors(selectClass(Iota.class), selectClass(Lambda.class))
                  .build());
    }
  }

  @Test
  void recordsAndSelectsJunit4Tests() throws IOException {
    launch(null);
    assertEquals(3, Events.RAN.size());
    assertTrue(Files.exists(root.resolve("target/frontrun/coverage.json.gz")), log.toString());
    Events.RAN.clear();

    Files.writeString(
        root.resolve("src/main/java/shop/Shop.java"), SHOP.replace("return 1;", "return 0;"));
    launch("affected");
    assertEquals(Set.of("Iota#one"), Set.copyOf(Events.RAN));
    assertTrue(
        log.toString(StandardCharsets.UTF_8).contains("frontrun: Running 1 of 3 tests."),
        log.toString());
  }
}
