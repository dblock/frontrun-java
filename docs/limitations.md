# Limitations

- Tests that run through the JUnit Vintage engine cannot be reordered. See [Frameworks](frameworks.md).
- Frontrun loads a Java agent into the test JVM, with no JVM arguments to add. JDK 21 and newer print a warning about that, which `-XX:+EnableDynamicAgentLoading` hides, and a later JDK may disallow it by default.
- It instruments only classes loaded from folders under the project root, so libraries and the JDK are never touched.
- A change to a constant counts as a line no test ran, because the compiler copies constants into the code that uses them, so Frontrun runs every test.
- Comment detection covers Java and Kotlin. A change to a Scala or Groovy file means every test runs.
- Gradle's `--tests` option cannot be seen, so a run that uses it saves a smaller map. A test the map knows nothing about counts as affected, so a smaller map never skips a test.
- A run that filters tests, with `FRONTRUN_ONLY`, the Maven `-Dtest` option, or TestNG groups, never replaces the saved data.
- Data from parallel runs on separate machines is not merged. Frontrun keeps the project's own parallelism within one JVM.
- Frontrun needs a Git repository.
