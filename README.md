<img src="assets/logo.svg" alt="Frontrun for Java logo: a coffee cup with a red and a green chevron rising from it like steam" width="107">

# Frontrun for Java

[![Test](https://github.com/dblock/frontrun-java/actions/workflows/test.yml/badge.svg)](https://github.com/dblock/frontrun-java/actions/workflows/test.yml) [![Lint](https://github.com/dblock/frontrun-java/actions/workflows/lint.yml/badge.svg)](https://github.com/dblock/frontrun-java/actions/workflows/lint.yml) [![Package](https://github.com/dblock/frontrun-java/actions/workflows/package.yml/badge.svg)](https://github.com/dblock/frontrun-java/actions/workflows/package.yml) [![Coverage Status](https://coveralls.io/repos/github/dblock/frontrun-java/badge.svg?branch=master)](https://coveralls.io/github/dblock/frontrun-java?branch=master)

Run the Java tests most likely to fail first, based on the code you changed and the tests that failed last time. For Ruby, see [frontrun-rb](https://github.com/dblock/frontrun-rb), for JavaScript, [frontrun-js](https://github.com/dblock/frontrun-js), and for .NET, [frontrun-dotnet](https://github.com/dblock/frontrun-dotnet).

## Installation

Nothing is published yet. Frontrun supports test projects on Java 17 and newer, with Maven or Gradle, Git, and JUnit Jupiter 5.8 or newer (including JUnit 6) or TestNG 7.5.1 or newer. JUnit 4 tests run through the JUnit Vintage engine are supported too, see below. Add the adapter for your framework as a test dependency.

```xml
<dependency>
  <groupId>org.dblock</groupId>
  <artifactId>frontrun-junit-jupiter</artifactId>
  <version>0.1.0</version>
  <scope>test</scope>
</dependency>
```

```groovy
testImplementation 'org.dblock:frontrun-junit-jupiter:0.1.0'
```

For TestNG, use `org.dblock:frontrun-testng` in the same way.

For JUnit 4, run the tests on the JUnit Platform with `org.junit.vintage:junit-vintage-engine` and add `frontrun-junit-jupiter`. Frontrun records and selects JUnit 4 tests, so `FRONTRUN_ONLY` works, but it cannot reorder them, because the Platform has no hook to order the tests of an engine. A native JUnit 4 adapter would need a listener configured in the build, since JUnit 4 has no service loader.

## Usage

Keep running your tests as before. Frontrun records what each test runs during a full passing run on a clean working tree, and orders the next runs so that the tests that cover your changes, and the tests that failed last time, run first.

To run only those tests, set `FRONTRUN_ONLY`.

```text
$ FRONTRUN_ONLY=affected mvn test
frontrun: Running 2 of 4 tests.
```

Frontrun loads an agent into the test JVM. JDK 21 and newer print a warning about that, which `-XX:+EnableDynamicAgentLoading` hides. Cache `target/frontrun`, or `build/frontrun` with Gradle, between CI runs. See [Design](DESIGN.md) for the rules.

## Contributing

See [Contributing](CONTRIBUTING.md), [Design](DESIGN.md), [Automated Contributor Instructions](AGENTS.md), [Releasing](RELEASING.md), [Security](SECURITY.md), and the [Changelog](CHANGELOG.md).

## License

See the [License](LICENSE).
