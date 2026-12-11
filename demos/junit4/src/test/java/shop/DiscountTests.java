package shop;

import static org.junit.Assert.assertEquals;

import java.math.BigDecimal;
import org.junit.Test;

public class DiscountTests {
  private final Discount discount = new Discount();

  @Test
  public void takesNothingOffSmallOrders() {
    assertEquals(0, BigDecimal.ZERO.compareTo(discount.amount(new BigDecimal("99.99"))));
  }

  @Test
  public void takesTenPercentOffOrdersOf100() {
    assertEquals(0, new BigDecimal("10").compareTo(discount.amount(new BigDecimal("100"))));
  }

  @Test
  public void takesTenPercentOffLargerOrders() {
    assertEquals(0, new BigDecimal("25").compareTo(discount.amount(new BigDecimal("250"))));
  }
}
