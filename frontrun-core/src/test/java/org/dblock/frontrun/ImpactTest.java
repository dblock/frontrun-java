package org.dblock.frontrun;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SortedSet;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;

class ImpactTest {
  private static final String FILE = "src/main/java/shop/Shop.java";

  private static SortedSet<Integer> set(Integer... lines) {
    return new TreeSet<>(List.of(lines));
  }

  private static final CoverageMap MAP =
      new CoverageMap(
          Map.of(
              "T#a", Map.of("shop/Shop.java", set(5)),
              "T#b", Map.of("shop/Shop.java", set(9))),
          Map.of("shop/Shop.java", set(5, 9, 12)));

  private static Impact impact(Integer... lines) {
    return Impact.of(new Changes.Result(null, Set.of(), Map.of(FILE, set(lines))), MAP);
  }

  @Test
  void picksTheTestsThatRanAChangedLine() {
    Impact impact = impact(5);
    assertFalse(impact.full());
    assertEquals(Set.of("T#a"), impact.tests());
    assertEquals(Set.of("T#a", "T#b"), impact(5, 9).tests());
  }

  @Test
  void passesChangedTestFilesThrough() {
    Impact impact =
        Impact.of(new Changes.Result(null, Set.of("src/test/java/ShopTest.java"), Map.of()), MAP);
    assertTrue(impact.tests().isEmpty());
    assertEquals(Set.of("src/test/java/ShopTest.java"), impact.changedTestFiles());
  }

  @Test
  void aFullRunStaysFullWithItsReason() {
    Impact impact =
        Impact.of(new Changes.Result("pom.xml always means a full run.", Set.of(), Map.of()), MAP);
    assertTrue(impact.full());
    assertEquals("pom.xml always means a full run.", impact.reason());
  }

  @Test
  void aLineThatCanRunButRanInNoTestMeansAFullRun() {
    Impact impact = impact(12);
    assertTrue(impact.full());
    assertEquals(FILE + " line 12 ran in no test.", impact.reason());
  }

  @Test
  void aLineWithoutCodeMapsToEveryTestOfTheFile() {
    Impact impact = impact(3);
    assertFalse(impact.full());
    assertEquals(Set.of("T#a", "T#b"), impact.tests());
  }

  @Test
  void aFileNoTestCoversMeansAFullRun() {
    Impact other =
        Impact.of(
            new Changes.Result(null, Set.of(), Map.of("src/main/java/shop/Cart.java", set(4))),
            MAP);
    assertTrue(other.full());
    assertEquals("src/main/java/shop/Cart.java is not covered by any test.", other.reason());
    CoverageMap unrun = new CoverageMap(Map.of("T#a", Map.of()), Map.of("shop/Shop.java", set(5)));
    Impact declaration = Impact.of(new Changes.Result(null, Set.of(), Map.of(FILE, set(3))), unrun);
    assertTrue(declaration.full());
  }
}
