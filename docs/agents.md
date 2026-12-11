# Installing Frontrun With an Agent

Follow these steps in the project that should use Frontrun.

1. Check the requirements: Java 17 or newer, Git, Maven or Gradle, and JUnit Jupiter 5.8.2 or newer, TestNG 7.5.1 or newer, or JUnit 4 tests run on the JUnit Platform with `junit-vintage-engine`. Stop and tell the user if one is missing.
2. Find the latest release of the adapter on Maven Central and add it as a test dependency, in the build file the project already uses. The adapter is `org.dblock.frontrun:frontrun-junit-jupiter` for JUnit Jupiter and JUnit 4, and `org.dblock.frontrun:frontrun-testng` for TestNG. Do not change other dependencies or plugin versions.
3. Make sure Git ignores the data folder, `target/frontrun` with Maven or `build/frontrun` with Gradle.
4. Commit the change, then run the full test suite once with `FRONTRUN_ONLY` unset. When every test passes, the data folder holds `baseline.json`, `coverage.json.gz`, and `history.json`. If it does not, tell the user what the run printed, and stop.
5. Add the section below to `AGENTS.md`, or to `CLAUDE.md` if that is the file the project uses, and commit it.
6. Tell the user what you added, and which command runs only the likely tests.

## Section to Add

```markdown
## Testing With Frontrun

This project uses Frontrun, which runs the tests most likely to fail first.

- While you work, run only the tests your change can affect: `FRONTRUN_ONLY=likely mvn test`, or `FRONTRUN_ONLY=likely ./gradlew test`. Frontrun prints `frontrun: Running 4 of 10 tests.` When it cannot connect a change to tests, it runs every test and says why.
- A selected run is fast feedback, not proof. Commit your change, then run the full suite with `FRONTRUN_ONLY` unset before you push.
- Frontrun records what each test runs only during a full passing run on a clean working tree, so the commit and the full run also keep the next selected run accurate.
- Do not delete `target/frontrun`, or `build/frontrun` with Gradle, and do not set `FRONTRUN_ENABLED=0`.
- Runs that filter tests, such as `mvn -Dtest=...`, never replace the recorded data. With Gradle, avoid `--tests` on the full run, because Frontrun cannot see it and saves a smaller map.
```
