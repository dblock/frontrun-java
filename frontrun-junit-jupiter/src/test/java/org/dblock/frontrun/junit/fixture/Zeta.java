package org.dblock.frontrun.junit.fixture;

import static org.junit.jupiter.api.Assertions.fail;

import org.junit.jupiter.api.Test;

public class Zeta {
  @Test
  void fails() {
    Events.ran("Zeta#fails", 5);
    fail("This test fails on purpose.");
  }
}
