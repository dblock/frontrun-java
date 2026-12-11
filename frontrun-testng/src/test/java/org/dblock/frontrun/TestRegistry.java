package org.dblock.frontrun;

/** Gives the adapter's tests the ids that instrumented code would call probes with. */
public final class TestRegistry {
  private TestRegistry() {}

  /** Returns the id of the {@code shop/Shop.java} fixture class, with its code on lines 5 and 9. */
  public static int shop() {
    int id = ClassRegistry.idOf("shop/Shop", "Shop.java");
    ClassRegistry.addLine(id, 5);
    ClassRegistry.addLine(id, 9);
    return id;
  }
}
