package org.dblock.fixture;

/** A fixture whose lines are marked with the method that runs them. */
public final class Shop {
  public Shop() {} // constructor

  public int a() {
    int price = 10; // a
    return price; // a
  }

  public int b() {
    int price = 20; // b
    return price; // b
  }

  public int never() {
    int price = 30; // never
    return price; // never
  }
}
