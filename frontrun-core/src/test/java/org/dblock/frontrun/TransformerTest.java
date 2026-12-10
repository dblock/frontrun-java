package org.dblock.frontrun;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.file.Path;
import java.security.CodeSource;
import java.security.ProtectionDomain;
import java.security.cert.Certificate;
import org.dblock.fixture.Shop;
import org.junit.jupiter.api.Test;

class TransformerTest {
  private static final Path ROOT = Path.of("").toAbsolutePath();
  private static final String SHOP = "org/dblock/fixture/Shop";

  private static byte[] shopBytes() throws IOException {
    try (InputStream in = Shop.class.getResourceAsStream("Shop.class")) {
      return in.readAllBytes();
    }
  }

  private static ProtectionDomain domainOf(Class<?> type) {
    return type.getProtectionDomain();
  }

  @Test
  void instrumentsAProjectClass() throws IOException {
    Agent.Transformer transformer = new Agent.Transformer(ROOT);
    assertNotNull(transformer.transform(null, SHOP, null, domainOf(Shop.class), shopBytes()));
  }

  @Test
  void skipsAnonymousClassesAndFrontrunItself() throws IOException {
    Agent.Transformer transformer = new Agent.Transformer(ROOT);
    ProtectionDomain domain = domainOf(Shop.class);
    assertNull(transformer.transform(null, null, null, domain, shopBytes()));
    assertNull(
        transformer.transform(null, "org/dblock/frontrun/Probes", null, domain, shopBytes()));
  }

  @Test
  void skipsClassesOutsideTheProject() throws IOException {
    Agent.Transformer other = new Agent.Transformer(ROOT.resolve("elsewhere"));
    assertNull(other.transform(null, SHOP, null, domainOf(Shop.class), shopBytes()));
    assertNull(new Agent.Transformer(ROOT).transform(null, SHOP, null, null, shopBytes()));
    ProtectionDomain noSource = new ProtectionDomain(null, null);
    assertNull(new Agent.Transformer(ROOT).transform(null, SHOP, null, noSource, shopBytes()));
  }

  @Test
  void skipsJarsAndLocationsThatAreNotPaths() throws Exception {
    URL jar = ROOT.resolve("not-a-folder.jar").toUri().toURL();
    ProtectionDomain inJar = new ProtectionDomain(new CodeSource(jar, (Certificate[]) null), null);
    assertFalse(Agent.Transformer.isProject(inJar, ROOT));
    URL remote = new URL("https://example.com/app.jar");
    ProtectionDomain notAFile =
        new ProtectionDomain(new CodeSource(remote, (Certificate[]) null), null);
    assertFalse(Agent.Transformer.isProject(notAFile, ROOT));
    assertTrue(Agent.Transformer.isProject(Shop.class, ROOT));
  }

  @Test
  void leavesBytesAloneWhenTheyCannotBeRead() {
    Agent.Transformer transformer = new Agent.Transformer(ROOT);
    assertNull(transformer.transform(null, SHOP, null, domainOf(Shop.class), new byte[] {1, 2}));
  }

  @Test
  void endingAnOuterScopeKeepsTheInnerOneCurrent() {
    Agent.install(ROOT);
    Recorder.Scope outer = Recorder.begin();
    Recorder.Scope inner = Recorder.begin();
    outer.end();
    new Shop().a();
    assertEquals(false, inner.end().isEmpty());
  }
}
