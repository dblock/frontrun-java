package shop;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class TaxTests {
  @Test
  void chargesTheRate() {
    assertEquals(0, new BigDecimal("4.00").compareTo(new Tax(new BigDecimal("0.08")).amount(new BigDecimal("50"))));
  }

  @Test
  void roundsToTheCent() {
    assertEquals(0, new BigDecimal("0.80").compareTo(new Tax(new BigDecimal("0.08")).amount(new BigDecimal("9.99"))));
  }
}
