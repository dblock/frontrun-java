package org.dblock.frontrun;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import org.dblock.fixture.Marker;
import org.dblock.fixture.Shop;
import org.junit.jupiter.api.Test;

class InstrumenterTest {
  private static byte[] bytesOf(Class<?> type) throws IOException {
    try (InputStream in = type.getResourceAsStream(type.getSimpleName() + ".class")) {
      return in.readAllBytes();
    }
  }

  @Test
  void addsProbesToAClassWithLines() throws IOException {
    byte[] original = bytesOf(Shop.class);
    byte[] rewritten = Instrumenter.instrument(original);
    assertNotNull(rewritten);
    assertTrue(rewritten.length > original.length);
  }

  @Test
  void leavesAnInterfaceWithoutLinesAlone() throws IOException {
    assertNull(Instrumenter.instrument(bytesOf(Marker.class)));
  }

  @Test
  void skipsAClassFileVersionItCannotRead() throws IOException {
    byte[] future = bytesOf(Shop.class).clone();
    future[7] = 99;
    assertNull(Instrumenter.instrument(future));
  }

  @Test
  void namesTheSourceFileFromTheClassAndItsAttribute() {
    assertEquals(
        "org/example/Shop.java",
        new ClassRegistry.Entry("org/example/Shop", "Shop.java").sourcePath());
    assertEquals("Shop.java", new ClassRegistry.Entry("Shop", null).sourcePath());
  }
}
