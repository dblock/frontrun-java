package shop;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Sales tax at a rate, rounded to the cent. */
public class Tax {
  private final BigDecimal rate;

  public Tax(BigDecimal rate) {
    this.rate = rate;
  }

  public BigDecimal amount(BigDecimal subtotal) {
    return subtotal.multiply(rate).setScale(2, RoundingMode.HALF_UP);
  }
}
