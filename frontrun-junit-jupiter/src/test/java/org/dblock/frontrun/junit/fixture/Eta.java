package org.dblock.frontrun.junit.fixture;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

public class Eta {
  @BeforeAll
  static void breaks() {
    throw new IllegalStateException("The setup fails on purpose.");
  }

  @Test
  void neverRuns() {
    Events.ran("Eta#neverRuns");
  }
}
