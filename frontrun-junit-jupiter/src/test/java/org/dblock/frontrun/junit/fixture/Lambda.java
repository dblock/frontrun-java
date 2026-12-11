package org.dblock.frontrun.junit.fixture;

import org.junit.Test;

public class Lambda {
  @Test
  public void other() {
    Events.ran("Lambda#other", 9);
  }
}
