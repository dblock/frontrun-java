package org.dblock.frontrun;

import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.TearDown;

/**
 * A whole test run through the session an adapter uses: start, order the tests, record each one,
 * and finish. It adds to a run what Frontrun costs on top of the tests themselves, which do no work
 * here.
 */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.MILLISECONDS)
@State(Scope.Benchmark)
@Fork(jvmArgsAppend = "-XX:+EnableDynamicAgentLoading")
public class SessionBenchmark {
  @Param({"100", "1000", "5000"})
  public int tests;

  private Workload workload;
  private List<TestRef> refs;
  private Map<String, Integer> index;
  private int[] ids;
  private Path root;
  private final PrintStream out = new PrintStream(OutputStream.nullOutputStream());

  @Setup
  public void setUp() throws Exception {
    workload = new Workload(tests);
    refs = workload.refs();
    index = new HashMap<>();
    for (int test = 0; test < tests; test++) {
      index.put(refs.get(test).key(), test);
    }
    ids = workload.ids();
    root = workload.repository();
    // A full passing run on a clean tree records the coverage map and the baseline.
    run(new Settings(null, null, true), true);
    if (!Files.exists(root.resolve("target/frontrun/coverage.json.gz"))) {
      throw new IllegalStateException("The recording run did not save a coverage map.");
    }
    workload.change(root);
    Session session = Session.start(root, new Settings(null, "affected", true), out);
    long selected = refs.stream().filter(session::isSelected).count();
    if (selected == 0 || selected == tests) {
      throw new IllegalStateException("The change should select some, not all, of the tests.");
    }
  }

  @TearDown
  public void tearDown() throws IOException {
    try (Stream<Path> paths = Files.walk(root)) {
      paths.sorted(Comparator.reverseOrder()).forEach(path -> path.toFile().delete());
    }
  }

  /** A run in the default order, after a change: it orders the tests and records every one. */
  @Benchmark
  public void run() {
    run(new Settings(null, null, true), false);
  }

  /** The same run with recording turned off, to separate the cost of ordering from recording. */
  @Benchmark
  public void runWithoutRecording() {
    run(new Settings(null, null, false), false);
  }

  private void run(Settings settings, boolean complete) {
    Session session = Session.start(root, settings, out);
    for (TestRef ref : session.arrange(refs)) {
      Session.Running running = session.begin(ref);
      for (int packed : workload.hits[index.get(ref.key())]) {
        Probes.hit(ids[packed / 1000], packed % 1000);
      }
      running.finish(false);
    }
    session.finish(complete);
  }
}
