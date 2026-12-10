package org.dblock.frontrun;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SortedSet;

/**
 * The lines each test ran, and the lines that can run at all, by source path.
 *
 * <p>A source path is relative to a source root, such as {@code org/example/Shop.java}.
 *
 * @param tests the lines of each source path that each test ran
 * @param executable the lines of each source path that hold code that can run
 */
public record CoverageMap(
    Map<String, Map<String, SortedSet<Integer>>> tests,
    Map<String, SortedSet<Integer>> executable) {

  /**
   * Returns the source paths that a project-relative path names, such as a path under {@code
   * src/main/java}.
   */
  List<String> keysMatching(String projectPath) {
    List<String> keys = new ArrayList<>();
    for (String key : executable.keySet()) {
      if (projectPath.equals(key) || projectPath.endsWith("/" + key)) {
        keys.add(key);
      }
    }
    return keys;
  }

  /** Returns the tests that ran a line of any of the source paths. */
  Set<String> testsCovering(List<String> keys, int line) {
    Set<String> covering = new LinkedHashSet<>();
    tests.forEach((test, files) -> {
      for (String key : keys) {
        SortedSet<Integer> lines = files.get(key);
        if (lines != null && lines.contains(line)) {
          covering.add(test);
        }
      }
    });
    return covering;
  }

  /** Returns the tests that ran any line of any of the source paths. */
  Set<String> testsCoveringAny(List<String> keys) {
    Set<String> covering = new LinkedHashSet<>();
    tests.forEach((test, files) -> {
      for (String key : keys) {
        SortedSet<Integer> lines = files.get(key);
        if (lines != null && !lines.isEmpty()) {
          covering.add(test);
        }
      }
    });
    return covering;
  }

  /** Returns whether a line holds code that can run in any of the source paths. */
  boolean isExecutable(List<String> keys, int line) {
    for (String key : keys) {
      SortedSet<Integer> lines = executable.get(key);
      if (lines != null && lines.contains(line)) {
        return true;
      }
    }
    return false;
  }
}
