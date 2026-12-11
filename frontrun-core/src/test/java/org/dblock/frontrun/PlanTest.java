package org.dblock.frontrun;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class PlanTest {
  private static final TestRef A = new TestRef("A#a", "shop.A");
  private static final TestRef B = new TestRef("B#b", "shop.B");
  private static final TestRef C = new TestRef("C#c", "shop.C$Inner");
  private static final TestRef D = new TestRef("D#d", "shop.D");

  private static History history() {
    History history = new History(Map.of());
    history.add("A#a", true, 50);
    history.add("D#d", false, 10);
    history.add("B#b", false, 5);
    return history;
  }

  private static Impact impact() {
    return new Impact(
        false,
        null,
        Set.of("A#a", "B#b"),
        Set.of("src/test/java/shop/C.java"),
        Set.of("A#a", "B#b", "C#c", "D#d"));
  }

  @Test
  void putsEachTestInATier() {
    Plan plan = new Plan(impact(), history(), 1);
    assertEquals(1, plan.tier(A));
    assertEquals(3, plan.tier(B));
    assertEquals(2, plan.tier(C));
    assertEquals(5, plan.tier(D));
    History failed = new History(Map.of());
    failed.add("D#d", true, 1);
    assertEquals(4, new Plan(impact(), failed, 1).tier(D));
  }

  @Test
  void ordersByTierThenDurationAndKeepsTiesInFrameworkOrder() {
    Plan plan = new Plan(impact(), history(), 1);
    assertEquals(List.of(A, C, B, D), plan.order(List.of(D, B, C, A)));
    Plan none = new Plan(null, new History(Map.of()), 1);
    assertEquals(List.of(D, B, C, A), none.order(List.of(D, B, C, A)));
  }

  @Test
  void selectsTestsUpToATier() {
    Plan plan = new Plan(impact(), history(), 1);
    assertEquals(List.of(A, C, B), plan.select(plan.order(List.of(A, B, C, D)), 4));
    assertEquals(List.of(A, C, B), plan.select(plan.order(List.of(A, B, C, D)), 3));
    assertEquals(List.of(A), plan.select(plan.order(List.of(A, B, C, D)), 1));
  }

  @Test
  void everyTestIsLikelyWhenTheImpactIsFull() {
    Plan plan = new Plan(new Impact(true, "x", Set.of(), Set.of(), Set.of()), history(), 1);
    assertEquals(1, plan.tier(A));
    assertEquals(3, plan.tier(D));
  }

  @Test
  void matchesAKotlinTestFileAndNamesNestedClassesByTheirOuterClass() {
    Plan plan =
        new Plan(
            new Impact(
                false, null, Set.of(), Set.of("src/test/kotlin/shop/K.kt"), Set.of("K#k", "L#l")),
            history(),
            1);
    assertEquals(2, plan.tier(new TestRef("K#k", "shop.K$Inner")));
    assertEquals(5, plan.tier(new TestRef("L#l", "shop.L")));
    assertEquals("shop/C", C.sourceBase());
    assertEquals("shop/A", A.sourceBase());
  }
}
