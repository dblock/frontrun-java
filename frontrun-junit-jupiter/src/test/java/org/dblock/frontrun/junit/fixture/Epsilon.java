package org.dblock.frontrun.junit.fixture;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

public class Epsilon {
  @Test
  void outer() {
    Events.ran("Epsilon#outer");
  }

  @Nested
  class Inner {
    @Test
    void inner() {
      Events.ran("Epsilon$Inner#inner");
    }
  }
}
