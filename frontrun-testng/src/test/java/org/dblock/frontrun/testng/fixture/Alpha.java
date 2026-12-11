package org.dblock.frontrun.testng.fixture;

import org.testng.annotations.Test;

public class Alpha {
  @Test
  public void one() {
    Events.ran("Alpha#one", 5);
  }

  @Test
  public void two() {
    Events.ran("Alpha#two");
  }
}
