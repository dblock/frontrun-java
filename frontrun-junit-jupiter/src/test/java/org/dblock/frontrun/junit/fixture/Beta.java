package org.dblock.frontrun.junit.fixture;

import org.junit.jupiter.api.Test;

public class Beta {
  @Test
  void m1() {
    Events.ran("Beta#m1");
  }

  @Test
  void m2() {
    Events.ran("Beta#m2");
  }

  @Test
  void m3() {
    Events.ran("Beta#m3");
  }

  @Test
  void m4() {
    Events.ran("Beta#m4", 9);
  }

  @Test
  void m5() {
    Events.ran("Beta#m5");
  }
}
