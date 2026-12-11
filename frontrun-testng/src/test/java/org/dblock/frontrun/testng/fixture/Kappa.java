package org.dblock.frontrun.testng.fixture;

import org.testng.annotations.Test;

public class Kappa {
  @Test(priority = 5)
  public void explicit() {
    Events.ran("Kappa#explicit", 9);
  }

  @Test
  public void plain() {
    Events.ran("Kappa#plain");
  }
}
