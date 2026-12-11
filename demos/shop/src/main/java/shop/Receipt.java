package shop;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** A printed receipt for a cart, with tax. */
public class Receipt {
  private final Cart cart;
  private final Tax tax;

  public Receipt(Cart cart) {
    this(cart, new Tax(new BigDecimal("0.08")));
  }

  public Receipt(Cart cart, Tax tax) {
    this.cart = cart;
    this.tax = tax;
  }

  public List<String> lines() {
    Map<Item, Integer> counts = new LinkedHashMap<>();
    for (Item item : cart.items()) {
      counts.merge(item, 1, Integer::sum);
    }

    List<String> lines = new ArrayList<>();
    counts.forEach(
        (item, count) ->
            lines.add(item.name() + " x" + count + " " + money(item.price().multiply(BigDecimal.valueOf(count)))));
    return lines;
  }

  public BigDecimal total() {
    return cart.total().add(tax.amount(cart.total()));
  }

  @Override
  public String toString() {
    List<String> lines = lines();
    lines.add("Total " + money(total()));
    return String.join("\n", lines);
  }

  private static String money(BigDecimal amount) {
    return amount.setScale(2, java.math.RoundingMode.HALF_UP).toPlainString();
  }
}
