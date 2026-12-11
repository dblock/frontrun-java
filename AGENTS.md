# Working on Frontrun for Java

Read [Contributing](CONTRIBUTING.md) for setup, commands, tests, and PR rules, and [Design](DESIGN.md) for the design. Frontrun orders and selects tests inside a project's own JUnit Jupiter, JUnit 4, or TestNG run. It is not a test runner, a remote service, or a test sharding tool.

## Rules to Keep

- The library is a Maven multi-module build. Modules live in `frontrun-*` directories, each with `src/main/java` and `src/test/java`. The parent `pom.xml` holds plugin versions and metadata.
- Compile with `--release 17` and support test JVMs on Java 17 and newer. Build and run CI on the latest LTS, and test the oldest supported one.
- The core module knows no test framework. Adapter modules depend on the core, never the other way around.
- Record only full runs of a clean working tree, and save coverage only when every test passed and `HEAD` did not move.
- Coverage may include more lines than a test ran, never fewer, so that a change never skips a test that runs it. When a change cannot be connected to tests, `FRONTRUN_ONLY` runs every test.
- Keep the project's own parallelism. Do not force tests to run one at a time to attribute coverage.
- Never break the user's run: configuration and data errors warn once on standard error and keep the framework's order.
- Write messages as full sentences that end with a period.
- Test behavior with real Maven and Gradle runs in subprocesses, not mocks alone. Aim for close to full line and branch coverage, and report gaps with reasons.
- Adapters register through `META-INF/services` and call only the core's public `Session`. A test is named `Class#method(parameterTypes)` the same way in the orderers, the filter, and the listener.
- Keep documented examples and settings true: `java scripts/CheckDocs.java`, part of `java scripts/Lint.java`, fails when a document names a script, module, version, or setting that does not exist. Add a setting to the source before documenting it.
- User documentation lives in `README.md`, which stays to installation and a first use, and in one page per topic in `docs/`: configuration, frameworks, continuous integration, limitations, and installing with an agent. `docs/agents.md` is fetched by URL from `master` by agents, so keep its steps and its pasted section true. Link a new page from the README's Documentation section, and keep DESIGN to design and rationale.
- Keep `demos/` working: `java scripts/CheckDemos.java` runs each demo's README steps against the packed artifacts, and fails when the output or a Frontrun message in a README is not what the demo prints. Re-record a demo with VHS from a clean, committed tree when its output changes, and shrink new recordings once with `java scripts/ShrinkDemos.java`.
- Validate with `mvn verify` and `java scripts/Lint.java` before every push, and with `java scripts/CheckPackage.java` when packaging or an adapter changes.

## Safety

- Do not drop runtimes, operating systems, coverage, or package checks from CI to save time.
- Do not merge, publish, dispatch the Release workflow, create release tags, set up the `release` environment or its secrets, or change repository protections without authorization. The workflow, not a person, pushes release commits and tags directly to `master`. See [Releasing](RELEASING.md).
- Keep the benchmarks in `frontrun-benchmarks` working. They check that their project behaves as planned before they time it. For a performance change, report measured before and after numbers from `java scripts/Benchmark.java`, as medians of repeated runs on the same idle machine.
- Keep `scripts/Release.java` and `java scripts/Release.java check` working when you change the poms, the changelog heading format, or the README install snippets, because a release edits them.
- Never force-push `master`. Preserve unrelated changes, and never discard work to clean up.
