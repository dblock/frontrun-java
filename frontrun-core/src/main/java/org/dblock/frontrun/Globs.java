package org.dblock.frontrun;

import java.nio.file.FileSystems;
import java.nio.file.PathMatcher;

/** Matches project-relative paths with {@code /} separators against glob patterns. */
final class Globs {
  private Globs() {}

  /**
   * Returns whether a path matches a pattern. A leading {@code **}{@code /} also matches the root.
   */
  static boolean matches(String pattern, String path) {
    if (matcher(pattern).matches(java.nio.file.Path.of(path))) {
      return true;
    }
    return pattern.startsWith("**/")
        && matcher(pattern.substring(3)).matches(java.nio.file.Path.of(path));
  }

  private static PathMatcher matcher(String pattern) {
    return FileSystems.getDefault().getPathMatcher("glob:" + pattern);
  }
}
