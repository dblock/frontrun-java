<img src="assets/logo.svg" alt="Frontrun for Java logo: a coffee cup with a red and a green chevron rising from it like steam" width="107">

# Frontrun for Java

[![Test](https://github.com/dblock/frontrun-java/actions/workflows/test.yml/badge.svg)](https://github.com/dblock/frontrun-java/actions/workflows/test.yml) [![Lint](https://github.com/dblock/frontrun-java/actions/workflows/lint.yml/badge.svg)](https://github.com/dblock/frontrun-java/actions/workflows/lint.yml) [![Package](https://github.com/dblock/frontrun-java/actions/workflows/package.yml/badge.svg)](https://github.com/dblock/frontrun-java/actions/workflows/package.yml) [![Coverage Status](https://coveralls.io/repos/github/dblock/frontrun-java/badge.svg?branch=master)](https://coveralls.io/github/dblock/frontrun-java?branch=master)

Run the Java tests most likely to fail first. Frontrun records which lines each test runs, then runs the tests that cover your change, and the tests that failed last time, before the rest, so a broken change fails in seconds instead of at the end of the suite. It works inside your own Maven or Gradle test run, with no extra step and no JVM arguments. For Ruby, see [frontrun-rb](https://github.com/dblock/frontrun-rb), for JavaScript, [frontrun-js](https://github.com/dblock/frontrun-js), and for .NET, [frontrun-dotnet](https://github.com/dblock/frontrun-dotnet).

## Installation

Paste this into your coding agent:

```text
Install Frontrun in this project: read https://raw.githubusercontent.com/dblock/frontrun-java/master/docs/agents.md and follow it.
```

To install manually:

Frontrun needs Java 17 or newer, Git, Maven or Gradle, and JUnit Jupiter 5.8.2 or newer, including JUnit 6, or TestNG 7.5.1 or newer. Add the adapter for your framework as a test dependency.

```xml
<dependency>
  <groupId>org.dblock.frontrun</groupId>
  <artifactId>frontrun-junit-jupiter</artifactId>
  <version>0.1.0</version>
  <scope>test</scope>
</dependency>
```

```groovy
testImplementation 'org.dblock.frontrun:frontrun-junit-jupiter:0.1.0'
```

For TestNG, use `org.dblock.frontrun:frontrun-testng` in the same way. JUnit 4 tests work through the JUnit Vintage engine, see [Frameworks](docs/frameworks.md).

## Usage

1. Add the dependency, and commit the change. Frontrun records only from a clean working tree.
2. Run your tests as you always do, for example `mvn test`. Nothing is printed. When every test passes, Frontrun saves what each test ran in `target/frontrun`, or `build/frontrun` with Gradle.
3. Change some code, and run only the tests that cover it.

```text
$ FRONTRUN_ONLY=affected mvn test
frontrun: Running 2 of 4 tests.
```

Without `FRONTRUN_ONLY`, all the tests run, with the likely failures first. Frontrun never fails a run by itself, and when it cannot tell what a change affects, it runs every test and says why.

![A recording of the JUnit Jupiter demo: a full run, a broken discount, only the likely tests, then all the tests with the failures first, and the fix](demos/jupiter/demo.gif)

## Documentation

- [Configuration](docs/configuration.md): the settings, the `frontrun.json` file, and how a change maps to tests.
- [Frameworks](docs/frameworks.md): JUnit Jupiter, TestNG, and JUnit 4.
- [Continuous Integration](docs/continuous-integration.md): keeping the data between runs on GitHub Actions.
- [Limitations](docs/limitations.md): what Frontrun cannot see.
- [Installing With an Agent](docs/agents.md): the steps an agent follows, and the instructions it adds to `AGENTS.md`.
- [Demos](demos/README.md): a small shop tested with JUnit Jupiter, TestNG, and JUnit 4, with recordings.

## Contributing

See [Contributing](CONTRIBUTING.md), [Design](DESIGN.md), [Automated Contributor Instructions](AGENTS.md), [Releasing](RELEASING.md), [Security](SECURITY.md), and the [Changelog](CHANGELOG.md).

## License

See the [License](LICENSE).
