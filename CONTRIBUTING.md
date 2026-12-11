# Contributing

Read [Design](DESIGN.md) and [Automated Contributor Instructions](AGENTS.md) before changing code.

## Setup and Validation

Requirements:

- JDK 25 or newer to build. The library targets Java 17.
- Maven 3.9 or newer, and Gradle for the package check.

Verify and prefer current stable releases when selecting or updating dependencies, tools, and GitHub Actions. Keep the supported runtime floor, Java 17, separate from development tool requirements.

```sh
mvn verify
java scripts/Lint.java
java scripts/CheckPackage.java
```

Run `mvn verify` and `java scripts/Lint.java` before every push, including PR updates, and `java scripts/CheckPackage.java` when packaging or an adapter changes, and `java scripts/CheckDemos.java` when a change alters what the demos show. `mvn verify` also writes the JaCoCo coverage report to `frontrun-core/target/site/jacoco/jacoco.xml`.

`java scripts/Lint.java` runs two checks:

- `mvn spotless:check` checks the formatting of the Java code with google-java-format, and of the Markdown documents with flexmark. Run `mvn spotless:apply` to fix it.
- `java scripts/CheckDocs.java` checks that the XML examples are well-formed, that the install snippets name modules of this repository at the next or the latest released version, that every `java scripts/<name>.java` command names a script that exists, and that every `FRONTRUN_*` variable and `frontrun.*` setting the documents mention appears in the source code.

Spell checking, title-case headings, one-line paragraphs, structural Markdown rules, and link checks have no Java tool yet, so nothing enforces them. Follow them anyway, and see [issue 12](https://github.com/dblock/frontrun-java/issues/12) for closing the gaps.

Keep Markdown paragraphs on one source line. Use title case for Markdown headings and for YAML workflow, job, and step display names, preserving proper names, acronyms, identifiers, and expressions. YAML display names are a convention without a checker.

Continuous integration has these conventions:

- Test, Lint, and Package are separate GitHub Actions workflows with least-privilege permissions, and a concurrency group that cancels superseded pull request runs.
- `.github/maven-settings.xml` makes the CI workflows download from Google's mirror of Maven Central, because Maven Central answers 429 Too Many Requests to busy GitHub runners and a build that has to download its plugins fails. The workflows pass it to Maven through the `MAVEN_ARGS` environment variable, which also reaches the Maven projects that `scripts/CheckPackage.java` and `scripts/CheckDemos.java` build, so local builds use Maven Central as usual. The release workflow does not use it. The Package workflow sets `CHECK_PACKAGE_GRADLE_INIT` to `.github/gradle-mirror.init.gradle`, which `scripts/CheckPackage.java` passes to the Gradle consumer it builds as an init script that replaces Maven Central with the same mirror.
- Each Test, Lint, and Package job caches `~/.m2/repository` with `actions/cache` under its own key, built from the job and its matrix entry and the hash of the poms. `setup-java`'s `cache: maven` is not used there, because it keeps one cache for every job on an operating system, and the first job to save it, even one that downloads little, decides what every other job finds in it.
- Each matrix uses one `matrix.entry` array of explicit inline combinations, without `include` or `exclude`.
- Test runs on Java 17, 21, and 25, on Linux, macOS, and Windows, and on the oldest and the latest JUnit with `-Djunit.version`, and on the oldest and the latest TestNG with `-Dtestng.version`.
- Package publishes the artifacts to a temporary feed, then builds Maven and Gradle projects against exactly those files. The oldest and the latest JUnit and TestNG are separate matrix entries, so they run at once.
- No Danger checks are configured.
- Test reports JaCoCo coverage to Coveralls, with one parallel report per matrix entry.

## Documentation

The README covers installation and a first use. Each topic users need has one page in `docs/`: [configuration](docs/configuration.md), [frameworks](docs/frameworks.md), [continuous integration](docs/continuous-integration.md), and [limitations](docs/limitations.md), and [installing with an agent](docs/agents.md). Check a behavior against the code before documenting it, and change the docs in the same pull request as the behavior. `java scripts/CheckDocs.java` reads the README and `docs/`, and fails when an example names a module, version, setting, or script that does not exist.

## Tests

Tests live in `src/test/java` of each module. The JUnit adapter's tests drive a real JUnit Launcher, and the TestNG adapter's tests drive a real `TestNG` run, both with the listeners loaded as a user's project loads them. `scripts/CheckPackage.java` is the check with real Maven and Gradle projects, and with a Maven project that has only JUnit 4 and the Vintage engine. Add focused behavioral tests for new or fixed behavior, including errors and edge cases. Prefer real Maven and Gradle subprocess and installed-artifact fixtures over mocks. Aim for coverage close to 100% of runtime code, inspect line and branch coverage, and report gaps rather than adding trivial assertions. Use `example.com` addresses in fixtures.

## Demos

`demos/` has a demo for each test framework: a small shop with ten tests. Each demo restores Frontrun from the artifacts packed into `target/demo-feed`, and its own `.m2` folder. See the [demos](demos/README.md) for the steps.

`java scripts/CheckDemos.java` runs the steps in each demo's README against a copy of the demos in a new Git repository, with the packed artifacts. It checks that the likely tests are the ones that cover a broken line or are in a changed test file, that full runs put them first with JUnit Jupiter and TestNG and keep the order with JUnit 4, and that every Frontrun message is in the demo's README. The Package workflow runs it.

Each demo's `demo.gif` and `demo.mp4` are recorded with [VHS](https://github.com/charmbracelet/vhs) from its `demo.tape`. When a change alters the demo output, pack Frontrun, commit the change, run `vhs demo.tape` in each demo's folder, and update the output in the demo's README. Frontrun treats uncommitted files as changes, so record from a clean tree, and commit each recording before the next. Then run `java scripts/ShrinkDemos.java` once on the new recordings, which needs `ffmpeg` and `gifsicle`, and commit the result. Running it again on shrunk files loses quality.

## Benchmarks

The `frontrun-benchmarks` module holds [JMH](https://github.com/openjdk/jmh) benchmarks of each phase of a run, and of a whole run through the session. It is not published. Run them from the repository root.

```sh
java scripts/Benchmark.java quick
java scripts/Benchmark.java full Plan
```

`quick` runs projects of 100 and 1,000 tests once in about a minute, and the Benchmarks workflow runs it, only when someone starts it by hand from the Actions tab, and posts its table to the job summary without asserting thresholds, because runners vary. It does not run on pull requests or pushes, so a download failure from Maven Central cannot fail them. `full` adds 5,000 tests, more iterations, and two forks. An optional regular expression picks benchmarks by name. Compare a change with its base by running the same command on both, on an idle machine, several times in alternation, and report medians.

## Pull Requests

- Start changes on a topic branch named `<username>/<topic>`, and work in a sibling worktree only for work that runs in parallel with other work.
- Split multiple changes into small stacked PRs. Each PR targets the branch below it, contains only its own layer, and has one coherent commit. Register stacks with `gh stack link`.
- Merge only with a rebase merge, and only when asked to.
- Amend task-owned branches and push with `--force-with-lease=refs/heads/<branch>:<sha>`, never plain `--force`. Never force-push `master`.
- After a merge, fetch with pruning, switch off the merged branch, and delete it and its clean worktree.
- Update documentation and the [Changelog](CHANGELOG.md) for features, improvements, and fixes. Entries look like `- [#123](https://github.com/dblock/frontrun-java/pull/123): Description - [@author](https://github.com/author).`
- Disclose in AI-authored PR descriptions and comments that the author is an AI acting on behalf of `@dblock`, and add a `Co-Authored-By` trailer to AI-assisted commits.
- See [Releasing](RELEASING.md) for releases, which need explicit authorization. `java scripts/Release.java check` and `mvn -Prelease verify -Dgpg.skip` validate release changes locally.
