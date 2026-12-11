package shop;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class DiscountTests {
  private final Discount discount = new Discount();

  @Test
  void takesNothingOffSmallOrders() {
    assertEquals(0, BigDecimal.ZERO.compareTo(discount.amount(new BigDecimal("99.99"))));
  }

  @Test
  void takesTenPercentOffOrdersOf100() {
    assertEquals(0, new BigDecimal("10").compareTo(discount.amount(new BigDecimal("100"))));
  }

  @Test
  void takesTenPercentOffLargerOrders() {
    assertEquals(0, new BigDecimal("25").compareTo(discount.amount(new BigDecimal("250"))));
  }
}
