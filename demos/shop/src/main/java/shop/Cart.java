package shop;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/** Items to buy, with a discount on large orders. */
public class Cart {
  private final Discount discount;
  private final List<Item> items = new ArrayList<>();

  public Cart() {
    this(new Discount());
  }

  public Cart(Discount discount) {
    this.discount = discount;
  }

  public List<Item> items() {
    return items;
  }

  public BigDecimal subtotal() {
    return items.stream().map(Item::price).reduce(BigDecimal.ZERO, BigDecimal::add);
  }

  public BigDecimal total() {
    return subtotal().subtract(discount.amount(subtotal()));
  }

  public Cart add(Item item, int quantity) {
    for (int i = 0; i < quantity; i++) {
      items.add(item);
    }

    return this;
  }
}
