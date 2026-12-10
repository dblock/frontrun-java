package org.dblock.frontrun;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import org.junit.jupiter.api.Test;

class HistoryTest {
  @Test
  void anUnknownTestHasNotFailedAndHasNoDuration() {
    History history = new History(Map.of());
    assertFalse(history.failedRecently("A#a", 1));
    assertEquals(0, history.durationMs("A#a"));
  }

  @Test
  void countsOnlyTheLastRunsAsRecent() {
    History history = new History(Map.of());
    history.add("A#a", true, 5);
    history.add("A#a", false, 7);
    assertFalse(history.failedRecently("A#a", 1));
    assertTrue(history.failedRecently("A#a", 2));
    assertEquals(7, history.durationMs("A#a"));
  }

  @Test
  void keepsTheLastTenRuns() {
    History history = new History(Map.of());
    history.add("A#a", true, 1);
    for (int i = 0; i < 10; i++) {
      history.add("A#a", false, 1);
    }
    assertEquals(10, history.entries().get("A#a").failures().size());
    assertFalse(history.failedRecently("A#a", 10));
  }
}
