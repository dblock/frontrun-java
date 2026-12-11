package org.dblock.frontrun;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.TearDown;

/** Compares a working tree that edits three files with its baseline commit, through Git. */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.MILLISECONDS)
@State(Scope.Benchmark)
public class ChangesBenchmark {
  @Param({"100", "1000", "5000"})
  public int tests;

  private Path root;
  private Changes.Rules rules;

  @Setup
  public void setUp() throws Exception {
    Workload workload = new Workload(tests);
    root = workload.repository();
    workload.change(root);
    rules = Changes.Rules.defaults();
    Changes.Result result = Changes.analyze(root, "HEAD", rules);
    if (result.isFull() || result.lines().size() != Workload.CHANGED_FILES) {
      throw new IllegalStateException("The benchmark project did not change as planned: " + result);
    }
  }

  @TearDown
  public void tearDown() throws IOException {
    try (Stream<Path> paths = Files.walk(root)) {
      paths.sorted(Comparator.reverseOrder()).forEach(path -> path.toFile().delete());
    }
  }

  @Benchmark
  public Changes.Result analyze() throws IOException {
    return Changes.analyze(root, "HEAD", rules);
  }
}
