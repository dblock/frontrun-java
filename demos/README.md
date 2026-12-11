# Demos

Each demo tests the same small shop in `shop/`, with items, a cart, a discount, tax, and a receipt, with one test framework. It shows Frontrun running the tests most likely to fail first.

- [JUnit Jupiter](jupiter/README.md)
- [TestNG](testng/README.md)
- [JUnit 4](junit4/README.md), which runs on the JUnit Platform through the Vintage engine, so Frontrun can only pick tests

Every demo compiles the sources in `shop/` with its own tests, through `<sourceDirectory>` in `pom.xml`, so Frontrun sees them under the project root. Each demo installs Frontrun from this checkout. `pom.xml` adds `../target/demo-feed` as a repository, and `.mvn/maven.config` restores into `.m2/` instead of `~/.m2`, so that a new pack of the same version is used. Each demo also has a tiny `Progress.java`, loaded through `META-INF/services`, that prints every test as it finishes. Frontrun records coverage only from a clean working tree, so run the steps in a clean checkout.

Pack Frontrun from the repository root before running a demo, and again after changing it.

```sh
mvn -B -q deploy -DskipTests -DaltDeploymentRepository=local::file:target/demo-feed
```

Each demo has a `demo.gif` and a `demo.mp4`, recorded with [VHS](https://github.com/charmbracelet/vhs) from its `demo.tape`. To record them again, pack Frontrun, commit any changes, including the recording of the demo before, then run `vhs demo.tape` in the demo's folder. Shrink the new recordings once with `java scripts/ShrinkDemos.java` from the repository root, as [Contributing](../CONTRIBUTING.md#demos) says, and commit the result.
