package org.dblock.frontrun;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.util.List;
import org.dblock.fixture.Branches;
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

  /**
   * Defines the class from the given bytes in a class loader of its own, so the JVM verifies it.
   */
  private static final class Loader extends ClassLoader {
    Loader() {
      super(InstrumenterTest.class.getClassLoader());
    }

    Class<?> define(String name, byte[] bytes) {
      return defineClass(name, bytes, 0, bytes.length);
    }
  }

  @Test
  void keepsTheFramesOfBranchTargetsSoTheClassStillVerifies() throws Exception {
    byte[] rewritten = Instrumenter.instrument(bytesOf(Branches.class));
    assertNotNull(rewritten);
    Class<?> type = new Loader().define(Branches.class.getName(), rewritten);
    Method describe = type.getMethod("describe", List.class);
    assertEquals(List.of("even 2", "odd 3", "done"), describe.invoke(null, List.of(2, 3)));
    Method everything = type.getMethod("everything", int.class);
    assertEquals("two other 300 1001 true 3", everything.invoke(null, 2));
    assertEquals("many fifty thousand 300 2002 true 3", everything.invoke(null, 50));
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
