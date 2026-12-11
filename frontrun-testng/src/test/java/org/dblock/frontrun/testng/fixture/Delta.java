package org.dblock.frontrun.testng.fixture;

import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

public class Delta {
  @DataProvider
  public Object[][] values() {
    return new Object[][] {{1}, {2}};
  }

  @Test(dataProvider = "values")
  public void p(int value) {
    Events.ran("Delta#p" + value, value == 2 ? new int[] {5} : new int[0]);
  }
}
