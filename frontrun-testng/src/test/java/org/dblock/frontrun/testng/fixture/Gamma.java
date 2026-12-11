package org.dblock.frontrun.testng.fixture;

import org.testng.annotations.BeforeClass;
import org.testng.annotations.Test;

public class Gamma {
  @BeforeClass
  public void setUp() {
    Events.hit(9);
  }

  @Test
  public void five() {
    Events.ran("Gamma#five");
  }

  @Test
  public void six() {
    Events.ran("Gamma#six");
  }
}
