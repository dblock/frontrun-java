package org.dblock.frontrun.testng.fixture;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.dblock.frontrun.Probes;
import org.dblock.frontrun.TestRegistry;

/** What the fixture tests did, in order. */
public final class Events {
  public static final List<String> RAN = Collections.synchronizedList(new ArrayList<>());

  private Events() {}

  /** Notes that a test ran and which lines of the {@code Shop} fixture it ran. */
  public static void ran(String test, int... lines) {
    RAN.add(test);
    hit(lines);
  }

  public static void hit(int... lines) {
    int shop = TestRegistry.shop();
    for (int line : lines) {
      Probes.hit(shop, line);
    }
  }
}
