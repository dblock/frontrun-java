package shop;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertTrue;

import java.math.BigDecimal;
import java.util.List;
import org.testng.annotations.Test;

public class ReceiptTests {
  private static Cart cart() {
    return new Cart().add(new Item("Book", new BigDecimal("25")), 2).add(new Item("Lamp", new BigDecimal("60")), 1);
  }

  @Test
  public void listsItems() {
    assertEquals(List.of("Book x2 50.00", "Lamp x1 60.00"), new Receipt(cart()).lines());
  }

  @Test
  public void totalsWithDiscountAndTax() {
    assertTrue(new Receipt(cart()).toString().endsWith("Total 106.92"));
  }
}
