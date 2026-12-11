package org.dblock.frontrun.junit.fixture;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

public class Gamma {
  @BeforeAll
  static void setUp() {
    Events.hit(9);
  }

  @Test
  void five() {
    Events.ran("Gamma#five");
  }

  @Test
  void six() {
    Events.ran("Gamma#six");
  }
}
