# Design

Frontrun orders and selects tests inside a project's own JUnit Jupiter, JUnit 4, or TestNG run, so the tests most likely to fail run first. It is not a test runner, a remote service, or a test sharding tool. It ports the design of [frontrun-rb](https://github.com/dblock/frontrun-rb), [frontrun-js](https://github.com/dblock/frontrun-js), and [frontrun-dotnet](https://github.com/dblock/frontrun-dotnet). This document records the current design and why. Settings, messages, and limitations for users are in [README](README.md) and [docs](docs/configuration.md).

## Goals

- Run the tests most likely to fail first: tests that cover changed lines, tests in changed test files, and tests that failed recently.
- Optionally run only those tests with `FRONTRUN_ONLY`, and run every test when a change cannot be connected to tests.
- Record what the next run needs during normal Maven and Gradle test runs, with no separate step to build a coverage map.

## Non-goals

- Merging data from parallel or sharded runs, and remote data stores.
- Running tests, splitting them across machines, or replacing the test runner.
- Test JVMs older than Java 17.
- Comment detection for Scala and Groovy. A change to those files means a full run.

## Alternatives

No open source Java tool was found that orders tests inside the runner by changed lines. [Ekstazi](https://github.com/gliga/ekstazi) is an academic class-level selector. Develocity Predictive Test Selection and Launchable are commercial and closed. Frontrun records per-test line coverage during normal runs, keeps the project's parallelism, and orders the whole suite, so a run with no filter still fails fast.

## Packages

Adding one test dependency is the whole setup. Each adapter registers itself through `META-INF/services`.

- `org.dblock.frontrun:frontrun-core` holds the framework-neutral runtime, the probe agent, the changed-line mapping, and the ordering.
- `org.dblock.frontrun:frontrun-junit-jupiter` and `org.dblock.frontrun:frontrun-testng` each depend on the core and on their framework. JUnit 4 has no module of its own, see below.

Test projects need Java 17 or newer. The library compiles with `--release 17`.

## Recording

Frontrun records which lines each test runs with its own ASM probes, not JaCoCo. JaCoCo's probes are booleans that stay set, so attributing lines to one test would need a reset after every test, which breaks the user's own JaCoCo report.

- A Java agent rewrites classes to call a static probe at each line. The JUnit extension attaches the agent to its own JVM, so users add no JVM arguments. JDK 21 and later print a four-line warning when an agent loads dynamically, which `-XX:+EnableDynamicAgentLoading` silences, and a future JDK will disallow it by default. A Gradle plugin and a Maven extension that set the argument are added only if self-attach proves unusable on supported JDKs.
- A hit on a test's own thread goes to that test. A hit with no current test, such as a static initializer or a thread a test started, goes to every running test. Over-attributing only runs a test earlier. Under-attributing could skip a test that should run, so it is never allowed.
- The agent instruments only classes loaded from folders under the project root, so libraries and the JDK are never touched, and it retransforms the project classes that loaded earlier. Probes are static calls with a class id and a line, which retransformation allows because they add no members.
- A probe goes in front of the first instruction of its line, after the stack map frame at that offset. ASM reports a line number before the frame, and a loop head or another branch target jumps to the frame, so a probe placed first made the JVM reject the class with a `VerifyError`. `InstrumenterTest` loads rewritten classes with loops, branches, and every kind of instruction in a class loader of their own, which makes the JVM verify them.
- Probes map to source lines through each class's line table, so Kotlin works like Java. Constants are inlined into callers, so a changed constant counts as a line no test ran.

## Data

Data lives in `frontrun.dir`, or `FRONTRUN_DIR`, which defaults to `build/frontrun/` for Gradle projects and `target/frontrun/` for Maven projects. It holds `baseline.json`, `coverage.json.gz`, and `history.json`, as in the other ports. A full passing run on a clean working tree writes the coverage map and baseline. A filtered run, a failing run, or a run with uncommitted changes never replaces them. `frontrun.json` in the project root lists paths to ignore and paths that always mean a full run.

## Changes

Frontrun diffs the baseline commit against the working tree, including uncommitted and untracked files, and maps changed lines in the baseline's line numbers.

- Hunks of only blank lines and comments are ignored, for Java and Kotlin.
- A changed line that no test ran, a new non-test file, and a file type Frontrun does not recognize mean every test is likely.
- `pom.xml`, `build.gradle` and `build.gradle.kts`, `settings.gradle*`, `gradle.properties`, version catalogs, `module-info.java`, `src/*/resources/**`, and `META-INF/services/**` always mean a full run.
- Renames count as a deleted file and a new file.
- Markdown files and `.github/` are ignored by default, and `frontrun.json` adds more ignored paths and full-run paths. A comment is a `//` line, a `/* */` block, or Javadoc, and Kotlin block comments nest. Text inside strings and text blocks is code.
- Changes come out as changed lines in the baseline's numbers, the changed or new test files, or a reason for a full run.

## Mapping Changes to Tests

Each changed line in the baseline's numbers maps to the tests that ran it.

- A line that can run, but no test ran, means every test is likely.
- A changed line with no code, such as a declaration, an import, or a constant that callers inline, maps to every test that ran any line of its file. When no test ran its file, or the file is not in the map, every test is likely.
- The map records which lines can run in each class that loaded, so a line that no test ran is told apart from a line with no code. A class that never loaded is not in the map.

## Order and Selection

Every test falls in one tier:

1. Covers a changed line and failed recently.
2. Lives in a new or changed test file.
3. Covers a changed line.
4. Failed recently.
5. Everything else.

A test failed recently when it failed in any of its last N recorded runs, where N is 1 by default and `recent` in `frontrun.json` changes it. Within a tier, shorter tests run first. Tests that tie keep the framework's order, so a project's own order, and a seed it sets, still apply. When there is no usable baseline, a test covers a changed line only if the change forces a full run, so the framework's order and the history decide.

`FRONTRUN_ONLY=likely`, or the system property `frontrun.only`, runs the tests in tiers 1 to 4, and `affected` runs tiers 1 to 3. With no usable baseline, or an unknown value, every test runs, and Frontrun says why on standard error.

## Sessions

A framework adapter talks to one `Session`. `start` reads `frontrun.json` and the data folder, diffs the baseline commit, and installs the agent. `arrange` orders and selects the discovered tests. `begin` and `finish` bracket each test, and `finish(complete)` saves the history, and the map and baseline only when the run was complete, passed, started and ended on the same `HEAD`, and left the working tree clean apart from the data folder. A session never breaks the user's run. Anything it cannot read becomes one warning on standard error, and the framework's order stays. A baseline commit missing from a shallow clone is fetched with `git fetch --depth=1 origin <sha>`.

## JUnit Jupiter

`frontrun-junit-jupiter` registers three JUnit Platform extension points through `META-INF/services`, so adding the dependency is the whole setup. It is compiled against JUnit 5.8.2, the first version with `ClassOrderer` and `LauncherSessionListener`, and tested on 5.8.2 and on the latest release.

- `FrontrunSessionListener` starts the session when the launcher session opens, before discovery, which installs the agent early, and finishes it when the session closes. It sets `junit.jupiter.testclass.order.default` and `junit.jupiter.testmethod.order.default` to the Frontrun orderers, unless a system property or `junit-platform.properties` already sets them. `@TestClassOrder` and `@TestMethodOrder` still win.
- `FrontrunClassOrderer` and `FrontrunMethodOrderer` sort by rank, which is the tier and then the recorded duration. A class ranks as its best test, counting its `@Nested` classes.
- `FrontrunFilter` is a post-discovery filter that leaves out the tests `FRONTRUN_ONLY` does not select. Runners that discover again for each class see tests more than once, so the summary counts distinct tests and prints once.
- `FrontrunExecutionListener` records each test. A test is a method named `Class#method(parameterTypes)`, so the invocations of a parameterized test merge into one. Code that runs during a class container, such as `@BeforeAll`, counts toward every test of the class that ran.

A run is complete when `FRONTRUN_ONLY` is not set and the `test` system property, which the Surefire `-Dtest` option sets, is not. The Gradle `--tests` option cannot be seen, so such a run saves a smaller map. A test the map has no data for counts as affected, so a smaller map never causes a test to be skipped.

## JUnit 4

There is no `frontrun-junit4` module. JUnit 4 has no service loader for listeners, so a native adapter would need a listener configured in every build, which is not the setup this project promises. JUnit 4 tests that run on the JUnit Platform through `junit-vintage-engine` already reach `frontrun-junit-jupiter`, which records them and applies `FRONTRUN_ONLY` to them, with the same `Class#method()` names. The Platform gives engines no ordering hook, so these tests keep their own order. `VintageTest` runs a JUnit 4 fixture through a real launcher on the oldest and the latest JUnit, and `scripts/CheckPackage.java` builds a Maven project that has only JUnit 4 and the Vintage engine, with no Jupiter. That project is why the adapter names its orderers in system properties and treats a missing `@Nested` as false, because the classes that implement Jupiter interfaces would not load there.

## TestNG

`frontrun-testng` registers `FrontrunListener` and `FrontrunTransformer` in `META-INF/services/org.testng.ITestNGListener`, which TestNG loads by itself, so adding the dependency is the whole setup. It is compiled against TestNG 7.5.1 and tested on that and on the latest release.

- `FrontrunTransformer` gives a test of tier 1 to 4 a negative priority, which is the only way to move a test ahead of tests of other classes, because TestNG groups the methods an interceptor returns by class. A test that has a priority of its own keeps it.
- `FrontrunListener` is the method interceptor, and it sets `preserve-order` to false so that the classes of a `<test>` can run in rank order. It leaves out the tests `FRONTRUN_ONLY` does not select, and it sorts the rest by priority and then rank.
- The same listener records each test. A test is named `Class#method(parameterTypes)`, so the invocations of a data provider merge into one. Code that runs around a class, such as `@BeforeClass`, counts toward every test of the class that ran.
- A run is complete when `FRONTRUN_ONLY` is not set, the `test` system property is not set, and no `<test>` includes or excludes groups. A failing configuration method keeps the map from being saved.

## Demos

`demos/` has one demo for each of JUnit Jupiter, TestNG, and JUnit 4 through the Vintage engine, all testing the same small shop. The shop's sources are in `demos/shop`, and each demo compiles them with its own tests through `<sourceDirectory>`, so that a demo is an ordinary Maven project and Frontrun sees the sources under its project root. Making the shop a separate module would have loaded it from a jar, which Frontrun never instruments.

A demo installs the packed artifacts from `target/demo-feed`, the way `CheckPackage` does, into its own local repository, so that a stale snapshot in `~/.m2` cannot hide a new pack. Surefire does not print individual tests, so each demo has a small listener that does, loaded through `META-INF/services` the way the adapters are. The TestNG listener skips the events of the dry run that Surefire's TestNG engine makes to discover tests, which it recognizes by the `testng.mode.dryrun` property.

The recordings are VHS tapes. `scripts/CheckDemos.java` runs the same steps against a copy of the demos in a new Git repository and checks the results, so the READMEs and recordings cannot drift from what Frontrun does. It checks that the demo with JUnit 4 keeps its order and the other two put the failures first, and it does not require an order among classes that rank the same, because those depend on recorded durations.

## Logo

`assets/logo.svg` is the logo and its editable source. It is hand-drawn for this project, with no third-party artwork, so it carries no other license. It keeps the identity of the other Frontrun projects, a rounded tile with a red chevron for the failing test that runs first and a green chevron for the passing tests, and adds a coffee cup for Java, with the chevrons rising from it like steam. There is no render step, because GitHub shows the SVG as it is. To change it, edit the SVG and check it at 107 pixels, the README size, and at 32 pixels.

## Benchmarks

`frontrun-benchmarks` uses JMH, the maintained benchmark harness of the OpenJDK, not hand-rolled timers. Its classes live in the `org.dblock.frontrun` package so that they can call the core's package-private phases, which works because the project does not use Java modules. The module is never deployed.

`Workload` builds a project of a given number of tests with a fixed seed, so every run sees the same one. A project of `n` tests has `n / 5` source files of 100 lines. Each test runs 20 lines of each of 5 files, and a change edits 2 lines of each of 3 files. Every benchmark checks in its setup that the project behaves as planned, for example that the change selects some of the tests, so a benchmark cannot time broken behavior.

The benchmarks time each phase on its own: `Changes.analyze` against a real Git repository, mapping changes to tests and ordering them, reading and writing the coverage map, rewriting a class to call probes, and one probe call. `SessionBenchmark` times a whole run through the public session, with and without recording, where the tests do no work, so it is what Frontrun adds to a run.

## Performance

The benchmarks showed where a run spends time, and each change below answers a measured hot spot.

- Git. A run starts several `git` processes, and the process start is most of the cost on small projects. `Changes.analyze` runs its three commands, and the `git show` of each changed file, at once on a pool of eight threads, and `Session.start` reads the repository root and `HEAD` with one command. A single `git cat-file --batch` process for the old file contents would cost less in total, but it needs its own parser, and the commands that run at once already take about as long as the slowest one.
- The coverage map. Gson writes many small pieces, and compressing each one was two thirds of the time to save the map. Gathering them in a 64 KiB buffer made saving about 30% faster with the same file. The fastest gzip level made saving four times faster but the file 57% larger, which is a poor trade for a save that happens only after a complete passing run, so it was rejected.
- Recording. A test's lines are sorted once when it ends, so the lines of a class are together and the source path of a class is looked up once, not once for every line.
- Ordering. A tier is worked out once per test, because a plan does not change. Sorting compared tiers over and over before. The first request for a tier costs a little more, which shows when the tests are selected without ever being ordered.

Parsing the coverage map is left alone, at about 4 ms per 1,000 tests. The remaining time is mostly the processes that Git needs.

## Continuous Integration

The workflows and their conventions are in [Contributing](CONTRIBUTING.md). Teams that use Frontrun cache the data folder between runs, see [Continuous Integration](docs/continuous-integration.md).
