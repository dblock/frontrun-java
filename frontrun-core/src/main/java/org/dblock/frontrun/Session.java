package org.dblock.frontrun;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;

/**
 * What a framework adapter uses: it orders and selects the tests of a run, then records each test.
 *
 * <p>A session never breaks the user's run. When anything cannot be read, it warns once on standard
 * error and leaves the framework's order alone.
 */
public final class Session {
  /** A test that is running. */
  public interface Running {
    /** Ends the test and keeps what it ran. */
    void finish(boolean failed);
  }

  private record Result(boolean failed, long durationMs, Map<String, SortedSet<Integer>> lines) {}

  private final PrintStream out;
  private final Settings settings;
  private final Path root;
  private final Store store;
  private final Config config;
  private final History history;
  private final String head;
  private final Plan plan;
  private final String impactReason;
  private final Map<String, Result> results = new ConcurrentHashMap<>();

  private Session(
      PrintStream out,
      Settings settings,
      Path root,
      Store store,
      Config config,
      History history,
      String head,
      Plan plan,
      String impactReason) {
    this.out = out;
    this.settings = settings;
    this.root = root;
    this.store = store;
    this.config = config;
    this.history = history;
    this.head = head;
    this.plan = plan;
    this.impactReason = impactReason;
  }

  /** Starts a session for the project in a folder, with the settings from the environment. */
  public static Session start(Path projectDir) {
    return start(projectDir, Settings.fromEnvironment(), System.err);
  }

  /** Starts a session. It returns a disabled session when the project cannot be used. */
  public static Session start(Path projectDir, Settings settings, PrintStream out) {
    try {
      Path root = Path.of(Git.run(projectDir, "rev-parse", "--show-toplevel").strip());
      String head = Git.run(root, "rev-parse", "HEAD").strip();
      Config config = Config.load(root, message -> warn(out, message));
      Store store = new Store(Store.directory(projectDir, settings.dir()));
      History history = loadHistory(store, out);
      Plan plan = null;
      String reason = null;
      try {
        Store.Baseline baseline = store.loadBaseline();
        CoverageMap coverage = baseline == null ? null : store.loadCoverage();
        if (coverage != null && hasCommit(root, baseline.commit())) {
          Changes.Result changes =
              Changes.analyze(
                  root, baseline.commit(), Changes.Rules.with(config.ignore(), config.fullRun()));
          Impact impact = Impact.of(changes, coverage);
          reason = impact.reason();
          plan = new Plan(impact, history, config.recent());
        }
      } catch (IOException | RuntimeException e) {
        warn(
            out,
            "The coverage data cannot be used, so the default order is kept: " + e.getMessage());
      }
      if (settings.record()) {
        Agent.install(root);
      }
      Plan used = plan != null ? plan : new Plan(null, history, config.recent());
      Session session =
          new Session(out, settings, root, store, config, history, head, used, reason);
      session.hasBaseline = plan != null;
      return session;
    } catch (IOException | RuntimeException e) {
      warn(out, "Frontrun is off for this run: " + e.getMessage());
      return disabled(out, settings);
    }
  }

  private boolean hasBaseline;
  private boolean enabled = true;

  private static Session disabled(PrintStream out, Settings settings) {
    History empty = new History(Map.of());
    Session session =
        new Session(
            out,
            settings,
            Path.of("."),
            new Store(Path.of(".")),
            Config.defaults(),
            empty,
            "",
            new Plan(null, empty, 1),
            null);
    session.enabled = false;
    return session;
  }

  private static History loadHistory(Store store, PrintStream out) {
    try {
      return store.loadHistory();
    } catch (IOException | RuntimeException e) {
      warn(out, "The history cannot be read, so it is ignored: " + e.getMessage());
      return new History(Map.of());
    }
  }

  private static boolean hasCommit(Path root, String commit) {
    if (exists(root, commit)) {
      return true;
    }
    try {
      Git.run(root, "fetch", "--quiet", "--depth=1", "origin", commit);
    } catch (IOException e) {
      return false;
    }
    return exists(root, commit);
  }

  private static boolean exists(Path root, String commit) {
    try {
      Git.run(root, "cat-file", "-e", commit + "^{commit}");
      return true;
    } catch (IOException e) {
      return false;
    }
  }

  private static void warn(PrintStream out, String message) {
    out.println("frontrun: " + message);
  }

  /**
   * Returns the tests to run, in the order to run them.
   *
   * <p>With {@code FRONTRUN_ONLY} set to {@code likely} or {@code affected}, tests that are not
   * likely are left out, unless there is no usable baseline, when every test stays.
   */
  public List<TestRef> arrange(List<TestRef> tests) {
    if (!enabled) {
      return tests;
    }
    List<TestRef> ordered = plan.order(tests);
    String only = settings.only();
    if (only == null) {
      return ordered;
    }
    int lastTier = "affected".equals(only) ? 3 : 4;
    if (!"likely".equals(only) && !"affected".equals(only)) {
      warn(out, "FRONTRUN_ONLY must be likely or affected, so every test runs.");
      return ordered;
    }
    if (!hasBaseline) {
      warn(out, "There is no usable baseline, so every test runs.");
      return ordered;
    }
    List<TestRef> selected = plan.select(ordered, lastTier);
    if (impactReason != null) {
      warn(out, "Running every test: " + impactReason);
    } else {
      warn(out, "Running " + selected.size() + " of " + tests.size() + " tests.");
    }
    return selected;
  }

  /** Starts recording a test on the calling thread. */
  public Running begin(TestRef test) {
    if (!enabled) {
      return failed -> {};
    }
    Recorder.Scope scope = settings.record() ? Recorder.begin() : null;
    long started = System.nanoTime();
    return failed -> {
      long durationMs = (System.nanoTime() - started) / 1_000_000;
      Map<String, SortedSet<Integer>> lines = scope == null ? Map.of() : scope.end();
      results.put(test.key(), new Result(failed, durationMs, lines));
    };
  }

  /**
   * Saves what the run learned.
   *
   * <p>The history is always updated. The coverage map and baseline are replaced only by a run of
   * every test that passed, on a clean working tree, when {@code HEAD} did not move.
   *
   * @param complete whether the run ran every test, with no filter
   */
  public void finish(boolean complete) {
    if (!enabled || results.isEmpty()) {
      return;
    }
    try {
      results.forEach((test, result) -> history.add(test, result.failed(), result.durationMs()));
      store.saveHistory(history);
      boolean passed = results.values().stream().noneMatch(Result::failed);
      if (settings.record()
          && complete
          && passed
          && head.equals(Git.run(root, "rev-parse", "HEAD").strip())
          && clean()) {
        Map<String, Map<String, SortedSet<Integer>>> tests = new TreeMap<>();
        results.forEach((test, result) -> tests.put(test, result.lines()));
        store.saveCoverage(new CoverageMap(tests, ClassRegistry.executableLines()));
        store.saveBaseline(head);
      }
    } catch (IOException | RuntimeException e) {
      warn(out, "The results could not be saved: " + e.getMessage());
    }
  }

  private boolean clean() throws IOException {
    Path dir = store.dir().toRealPath();
    String status;
    if (dir.startsWith(root.toRealPath())) {
      String relative = root.toRealPath().relativize(dir).toString().replace('\\', '/');
      status =
          Git.run(
              root,
              "status",
              "--porcelain",
              "-z",
              "--untracked-files=all",
              "--",
              ".",
              ":(exclude)" + relative);
    } else {
      status = Git.run(root, "status", "--porcelain", "-z", "--untracked-files=all");
    }
    return status.isEmpty();
  }
}
