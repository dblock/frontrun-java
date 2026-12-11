package org.dblock.frontrun.testng.fixture;

import org.testng.annotations.Test;

public class Beta {
  @Test
  public void m1() {
    Events.ran("Beta#m1");
  }

  @Test
  public void m2() {
    Events.ran("Beta#m2");
  }

  @Test
  public void m3() {
    Events.ran("Beta#m3");
  }

  @Test
  public void m4() {
    Events.ran("Beta#m4", 9);
  }

  @Test
  public void m5() {
    Events.ran("Beta#m5");
  }
}
