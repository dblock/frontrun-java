# Frameworks

Adding the adapter as a test dependency is the whole setup, because each one registers itself with its framework.

## JUnit Jupiter

Use `org.dblock.frontrun:frontrun-junit-jupiter` with JUnit Jupiter 5.8.2 or newer, including JUnit 6.

- Test classes and test methods run in Frontrun's order, unless the project sets its own order with a property, `junit-platform.properties`, `@TestClassOrder`, or `@TestMethodOrder`, which win.
- A test is a method, so the runs of a parameterized test count as one test. Code that runs once for a class, such as `@BeforeAll`, counts toward every test of that class.

## TestNG

Use `org.dblock.frontrun:frontrun-testng` with TestNG 7.5.1 or newer.

- Frontrun gives tests that matter a negative priority so they run ahead of the tests of other classes, and a test with a priority of its own keeps it. It turns `preserve-order` off, so the classes of a `<test>` can run in Frontrun's order.
- The runs of a data provider count as one test. Code that runs around a class, such as `@BeforeClass`, counts toward every test of that class.

## JUnit 4

There is no JUnit 4 adapter, because JUnit 4 has no way to load a listener by itself and every build would need a line of configuration. Run the JUnit 4 tests on the JUnit Platform instead, with `org.junit.vintage:junit-vintage-engine` and `org.dblock.frontrun:frontrun-junit-jupiter`.

Frontrun then records the tests and `FRONTRUN_ONLY` selects them, but it cannot reorder them, because the Platform has no way to order the tests of one engine.
