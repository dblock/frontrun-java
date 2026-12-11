package org.dblock.frontrun.junit.fixture;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

public class Delta {
  @ParameterizedTest
  @ValueSource(ints = {1, 2})
  void p(int value) {
    Events.ran("Delta#p" + value, value == 2 ? new int[] {5} : new int[0]);
  }
}
