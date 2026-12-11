# JUnit 4 Demo

The [shop](../shop) tested with JUnit 4. The tests are JUnit 4 tests, run on the JUnit Platform by `junit-vintage-engine`. `pom.xml` has one Frontrun dependency, `frontrun-junit-jupiter`, and `Progress.java` prints each test as it finishes. The demo shows Frontrun running the tests most likely to fail first.

![JUnit 4 demo](demo.gif)

The recording breaks the discount, runs only the likely tests, then all the tests, and fixes it. It is also an [MP4 video](demo.mp4).

## Setup

Pack Frontrun as the [demos](../README.md) say, then run the demo from this folder, in a clean checkout. This shell function makes `mvn` print only the tests that `Progress.java` prints, Maven's totals, and the messages from Frontrun, so the output below is short. Leave it out to see all of Maven's output.

```sh
mvn() { command mvn "$@" 2>&1 | grep -E '^(frontrun:|passed|failed) |^\[(INFO|ERROR)\] Tests run: [0-9]+, F[^-]*$'; }
```

## 1. Record a Baseline

A full passing run of a clean working tree records which lines each test runs, in `target/frontrun`. Frontrun prints nothing, and the tests run in the framework's own order.

```console
$ mvn -B test
passed shop.TaxTests.roundsToTheCent
passed shop.TaxTests.chargesTheRate
passed shop.ReceiptTests.listsItems
passed shop.ReceiptTests.totalsWithDiscountAndTax
passed shop.CartTests.discountsLargeOrders
passed shop.CartTests.addsItems
passed shop.CartTests.addsUpPrices
passed shop.DiscountTests.takesTenPercentOffLargerOrders
passed shop.DiscountTests.takesTenPercentOffOrdersOf100
passed shop.DiscountTests.takesNothingOffSmallOrders
[INFO] Tests run: 10, Failures: 0, Errors: 0, Skipped: 0
```

## 2. Break a Line

Make the discount 20% instead of 10%.

```sh
sed -i '' 's|valueOf(10))|valueOf(5))|' ../shop/src/main/java/shop/Discount.java
```

On Linux, use `sed -i` without `''`.

Run only the likely tests. The 4 tests that cover the changed line run, and fail.

```console
$ FRONTRUN_ONLY=likely mvn -B test
frontrun: Running 4 of 10 tests.
failed shop.ReceiptTests.totalsWithDiscountAndTax
failed shop.CartTests.discountsLargeOrders
failed shop.DiscountTests.takesTenPercentOffLargerOrders
failed shop.DiscountTests.takesTenPercentOffOrdersOf100
[ERROR] Tests run: 4, Failures: 4, Errors: 0, Skipped: 0
```

Run all the tests. Frontrun cannot reorder JUnit 4 tests, because the JUnit Platform has no hook to order the tests of an engine. They keep their own order, so the failures are not first. The working tree has changes, so this run records results but no coverage.

```console
$ mvn -B test
passed shop.TaxTests.roundsToTheCent
passed shop.TaxTests.chargesTheRate
passed shop.ReceiptTests.listsItems
failed shop.ReceiptTests.totalsWithDiscountAndTax
failed shop.CartTests.discountsLargeOrders
passed shop.CartTests.addsItems
passed shop.CartTests.addsUpPrices
failed shop.DiscountTests.takesTenPercentOffLargerOrders
failed shop.DiscountTests.takesTenPercentOffOrdersOf100
passed shop.DiscountTests.takesNothingOffSmallOrders
[ERROR] Tests run: 10, Failures: 4, Errors: 0, Skipped: 0
```

## 3. Fix It

Undo the change and run all the tests. The tests that just failed still run first, and pass. This run is full, passing, and clean, so it records a new baseline.

```console
$ git checkout -- ../shop
$ mvn -B test
passed shop.TaxTests.roundsToTheCent
passed shop.TaxTests.chargesTheRate
passed shop.ReceiptTests.listsItems
passed shop.ReceiptTests.totalsWithDiscountAndTax
passed shop.CartTests.discountsLargeOrders
passed shop.CartTests.addsItems
passed shop.CartTests.addsUpPrices
passed shop.DiscountTests.takesTenPercentOffLargerOrders
passed shop.DiscountTests.takesTenPercentOffOrdersOf100
passed shop.DiscountTests.takesNothingOffSmallOrders
[INFO] Tests run: 10, Failures: 0, Errors: 0, Skipped: 0
```

## 4. Change a Test

Rename a test. The tests in a changed test file run, even when they cover no changed line.

```sh
sed -i '' 's/chargesTheRate/chargesEightPercent/' src/test/java/shop/TaxTests.java
```

```console
$ FRONTRUN_ONLY=likely mvn -B test
frontrun: Running 2 of 10 tests.
passed shop.TaxTests.chargesEightPercent
passed shop.TaxTests.roundsToTheCent
[INFO] Tests run: 2, Failures: 0, Errors: 0, Skipped: 0
```

## Reset

```sh
git checkout -- .
rm -rf target
```
