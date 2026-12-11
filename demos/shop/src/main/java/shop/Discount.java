package shop;

import java.math.BigDecimal;

/** Takes 10% off orders of 100.00 or more. */
public class Discount {
  public BigDecimal amount(BigDecimal subtotal) {
    if (subtotal.compareTo(BigDecimal.valueOf(100)) < 0) {
      return BigDecimal.ZERO;
    }

    return subtotal.divide(BigDecimal.valueOf(10));
  }
}
