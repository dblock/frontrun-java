package org.dblock.frontrun.junit.fixture;

import org.junit.jupiter.api.Test;

public class Alpha {
  @Test
  void one() {
    Events.ran("Alpha#one", 5);
  }

  @Test
  void two() {
    Events.ran("Alpha#two");
  }
}
