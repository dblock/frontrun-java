package org.dblock.frontrun.testng.fixture;

import org.testng.Assert;
import org.testng.annotations.Test;

public class Zeta {
  @Test
  public void fails() {
    Events.ran("Zeta#fails", 5);
    Assert.fail("This test fails on purpose.");
  }
}
