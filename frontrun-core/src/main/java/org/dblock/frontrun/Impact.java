package org.dblock.frontrun;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SortedSet;

/**
 * The tests that cover what changed.
 *
 * @param full whether every test is likely, because a change cannot be connected to tests
 * @param reason why every test is likely, or null
 * @param tests the tests that ran a changed line, when not full
 * @param changedTestFiles the changed or new test files, relative to the project
 * @param known the tests the coverage map has data for, so that a test it lacks counts as affected
 */
record Impact(
    boolean full,
    String reason,
    Set<String> tests,
    Set<String> changedTestFiles,
    Set<String> known) {
  /** Connects changed lines to the tests that ran them. */
  static Impact of(Changes.Result changes, CoverageMap map) {
    if (changes.isFull()) {
      return everything(changes.fullReason());
    }
    Set<String> tests = new LinkedHashSet<>();
    for (Map.Entry<String, SortedSet<Integer>> changed : changes.lines().entrySet()) {
      String path = changed.getKey();
      List<String> keys = map.keysMatching(path);
      if (keys.isEmpty()) {
        return everything(path + " is not covered by any test.");
      }
      for (int line : changed.getValue()) {
        Set<String> covering = map.testsCovering(keys, line);
        if (!covering.isEmpty()) {
          tests.addAll(covering);
        } else if (map.isExecutable(keys, line)) {
          return everything(path + " line " + line + " ran in no test.");
        } else {
          // A line without code, such as a declaration or a constant that callers inline,
          // can change what any test of the file sees.
          Set<String> any = map.testsCoveringAny(keys);
          if (any.isEmpty()) {
            return everything(path + " is not covered by any test.");
          }
          tests.addAll(any);
        }
      }
    }
    return new Impact(false, null, tests, changes.changedTests(), map.tests().keySet());
  }

  private static Impact everything(String reason) {
    return new Impact(true, reason, Set.of(), Set.of(), Set.of());
  }
}
