package shop;

import static org.testng.Assert.assertEquals;

import java.math.BigDecimal;
import java.util.List;
import org.testng.annotations.Test;

public class CartTests {
  private static final Item BOOK = new Item("Book", new BigDecimal("25"));

  @Test
  public void addsItems() {
    assertEquals(List.of(BOOK, BOOK), new Cart().add(BOOK, 2).items());
  }

  @Test
  public void addsUpPrices() {
    assertEquals(0, new BigDecimal("75").compareTo(new Cart().add(BOOK, 3).subtotal()));
  }

  @Test
  public void discountsLargeOrders() {
    assertEquals(0, new BigDecimal("90").compareTo(new Cart().add(BOOK, 4).total()));
  }
}
