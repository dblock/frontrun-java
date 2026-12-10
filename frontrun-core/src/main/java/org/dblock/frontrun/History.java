package org.dblock.frontrun;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** How each test did in its last runs, and how long it took. */
public final class History {
  private static final int KEPT = 10;

  /**
   * One test's record.
   *
   * @param failures whether the test failed in each of its last runs, newest first
   * @param durationMs how long the test took in its last run
   */
  public record Entry(List<Boolean> failures, long durationMs) {}

  private final Map<String, Entry> entries;

  /** Creates a history from stored entries. */
  public History(Map<String, Entry> entries) {
    this.entries = new HashMap<>(entries);
  }

  /** Returns the stored entries. */
  public Map<String, Entry> entries() {
    return Map.copyOf(entries);
  }

  /** Returns whether a test failed in any of its last {@code runs} runs. */
  boolean failedRecently(String test, int runs) {
    Entry entry = entries.get(test);
    if (entry == null) {
      return false;
    }
    return entry.failures().stream().limit(runs).anyMatch(failed -> failed);
  }

  /** Returns how long a test took in its last run, or zero when unknown. */
  long durationMs(String test) {
    Entry entry = entries.get(test);
    return entry == null ? 0 : entry.durationMs();
  }

  /** Records a run of a test. */
  void add(String test, boolean failed, long durationMs) {
    List<Boolean> failures = new ArrayList<>();
    failures.add(failed);
    Entry old = entries.get(test);
    if (old != null) {
      failures.addAll(old.failures());
    }
    entries.put(
        test,
        new Entry(List.copyOf(failures.subList(0, Math.min(KEPT, failures.size()))), durationMs));
  }
}
