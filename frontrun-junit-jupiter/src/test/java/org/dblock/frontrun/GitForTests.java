package org.dblock.frontrun;

import java.io.IOException;
import java.nio.file.Path;

/** Lets the adapter's tests run git in a temporary repository. */
public final class GitForTests {
  private GitForTests() {}

  public static String run(Path root, String... arguments) throws IOException {
    return Git.run(root, arguments);
  }
}
