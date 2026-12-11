# Configuration

Frontrun works with no configuration. Each setting is a system property or an environment variable, and the property wins. With Gradle, use the environment variable, because Gradle does not pass system properties to the test JVM by itself.

## Settings

|      Property      |      Variable      |                                                                                                     Meaning                                                                                                     |
|--------------------|--------------------|-----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `frontrun.only`    | `FRONTRUN_ONLY`    | `likely` runs the tests that cover a change, failed recently, or are in a changed test file. `affected` runs only the tests that cover a change or are in a changed test file. Any other value runs every test. |
| `frontrun.dir`     | `FRONTRUN_DIR`     | The folder for the data. The default is `target/frontrun`, or `build/frontrun` in a Gradle project.                                                                                                             |
| `frontrun.record`  | `FRONTRUN_RECORD`  | `0` stops recording, so the tests run without probes and no coverage is saved.                                                                                                                                  |
| `frontrun.enabled` | `FRONTRUN_ENABLED` | `0` turns Frontrun off completely.                                                                                                                                                                              |

`likely` and `affected` differ in one example: a test that failed last time but does not touch your change runs with `likely` and is left out with `affected`.

Frontrun says what it did on standard error, and only when `FRONTRUN_ONLY` is set.

```text
frontrun: Running 2 of 4 tests.
frontrun: Running every test: pom.xml always means a full run.
frontrun: Running every test: src/main/java/example/Cart.java line 12 ran in no test.
frontrun: There is no usable baseline, so every test runs.
```

## The frontrun.json File

An optional `frontrun.json` in the project root tunes how changes count.

```json
{
  "ignore": ["docs/**"],
  "fullRun": ["config/**"],
  "recent": 3
}
```

- `ignore` lists paths, as glob patterns, whose changes never matter. Markdown files and `.github/` are always ignored.
- `fullRun` lists paths whose changes always mean every test runs.
- `recent` is how many of a test's last runs count as recent, so `3` treats a test that failed in any of its last three runs as failed recently. The default is 1.

A file that cannot be read is reported once, and the defaults are used.

## How a Change Maps to Tests

Frontrun compares your working tree, including uncommitted and untracked files, with the commit of the last full passing run.

- A changed line that some tests ran selects those tests.
- A change that only touches comments or blank lines in Java and Kotlin files is ignored.
- A new test file, or a changed one, runs first.
- Every test runs when a change cannot be connected to tests: a changed line that no test ran, a new source file, which includes a renamed one, a file type Frontrun does not know, or a build or resource file such as `pom.xml`, `build.gradle`, `gradle.properties`, `module-info.java`, `src/*/resources/**`, and `META-INF/services/**`.

Within the tests that run, the order is: tests that cover a change and failed recently, then tests in changed test files, then tests that cover a change, then tests that failed recently, then everything else. Shorter tests go first within each group, and tests that tie keep the framework's order.

## What Is Saved

Frontrun saves its data only after a full run in which every test passed, on a clean working tree, with `HEAD` unmoved. The folder holds `baseline.json`, `coverage.json.gz`, and `history.json`. Add the folder to `.gitignore`, which `target/` and `build/` usually already are.
