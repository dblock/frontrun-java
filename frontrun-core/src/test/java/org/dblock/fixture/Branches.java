package org.dblock.fixture;

import java.util.ArrayList;
import java.util.List;

/** A fixture whose branch targets and loop heads have stack map frames. */
public final class Branches {
  private static int calls;

  private Branches() {}

  public static List<String> describe(List<Integer> numbers) {
    List<String> lines = new ArrayList<>();
    for (int number : numbers) {
      if (number % 2 == 0) {
        lines.add("even " + number);
      } else {
        lines.add("odd " + number);
      }
    }
    try {
      return lines;
    } finally {
      lines.add("done");
    }
  }

  /** Uses every kind of instruction that a probe can go in front of. */
  public static String everything(int choice) {
    calls++;
    int[][] grid = new int[2][3];
    grid[1][2] = 300;
    Runnable lambda = () -> calls += 1000;
    lambda.run();
    String dense;
    switch (choice) {
      case 1:
        dense = "one";
        break;
      case 2:
        dense = "two";
        break;
      case 3:
        dense = "three";
        break;
      default:
        dense = "many";
    }
    String sparse;
    switch (choice * 1000) {
      case 1000:
        sparse = "thousand";
        break;
      case 50000:
        sparse = "fifty thousand";
        break;
      default:
        sparse = "other";
    }
    int sum = 0;
    for (int i = 0; i < 3; i++) {
      sum += i;
    }
    Object boxed = Integer.valueOf(choice);
    return dense
        + " "
        + sparse
        + " "
        + grid[1][2]
        + " "
        + calls
        + " "
        + (boxed instanceof Integer)
        + " "
        + sum;
  }
}
