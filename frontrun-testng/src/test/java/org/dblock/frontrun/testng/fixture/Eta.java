package org.dblock.frontrun.testng.fixture;

import org.testng.annotations.BeforeClass;
import org.testng.annotations.Test;

public class Eta {
  @BeforeClass
  public void breaks() {
    throw new IllegalStateException("The setup fails on purpose.");
  }

  @Test
  public void neverRuns() {
    Events.ran("Eta#neverRuns");
  }
}
