package org.dblock.frontrun;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Puts each test in a tier, orders tests by tier, and selects the likely ones.
 *
 * <ol>
 *   <li>Covers a changed line and failed recently.
 *   <li>Lives in a new or changed test file.
 *   <li>Covers a changed line.
 *   <li>Failed recently.
 *   <li>Everything else.
 * </ol>
 *
 * Within a tier, shorter tests run first, and tests that tie keep the framework's order.
 */
final class Plan {
  private final Impact impact;
  private final History history;
  private final int recent;
  private final Map<TestRef, Integer> tiers = new ConcurrentHashMap<>();

  Plan(Impact impact, History history, int recent) {
    this.impact = impact;
    this.history = history;
    this.recent = recent;
  }

  /** Returns the tier of a test, worked out once because a plan does not change. */
  int tier(TestRef test) {
    return tiers.computeIfAbsent(test, this::work);
  }

  private int work(TestRef test) {
    boolean covers =
        impact != null
            && (impact.full()
                || impact.tests().contains(test.key())
                || !impact.known().contains(test.key()));
    boolean failed = history.failedRecently(test.key(), recent);
    if (covers && failed) {
      return 1;
    }
    if (inChangedTestFile(test)) {
      return 2;
    }
    if (covers) {
      return 3;
    }
    return failed ? 4 : 5;
  }

  private boolean inChangedTestFile(TestRef test) {
    if (impact == null) {
      return false;
    }
    for (String extension : List.of(".java", ".kt")) {
      String source = test.sourceBase() + extension;
      for (String changed : impact.changedTestFiles()) {
        if (changed.equals(source) || changed.endsWith("/" + source)) {
          return true;
        }
      }
    }
    return false;
  }

  /** Returns the tests in tier order. */
  List<TestRef> order(List<TestRef> tests) {
    List<TestRef> ordered = new ArrayList<>(tests);
    ordered.sort(
        Comparator.comparingInt(this::tier)
            .thenComparingLong(test -> history.durationMs(test.key())));
    return ordered;
  }

  /** Returns the tests whose tier is at most {@code lastTier}, in their given order. */
  List<TestRef> select(List<TestRef> tests, int lastTier) {
    return tests.stream().filter(test -> tier(test) <= lastTier).toList();
  }
}
