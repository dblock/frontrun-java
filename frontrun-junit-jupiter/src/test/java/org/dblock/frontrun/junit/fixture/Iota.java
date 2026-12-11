package org.dblock.frontrun.junit.fixture;

import org.junit.Test;

/** A JUnit 4 test class, which the Vintage engine runs on the JUnit Platform. */
public class Iota {
  @Test
  public void one() {
    Events.ran("Iota#one", 5);
  }

  @Test
  public void two() {
    Events.ran("Iota#two");
  }
}
