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

/** Writes and reads the compressed coverage map. */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.MILLISECONDS)
@State(Scope.Benchmark)
public class StoreBenchmark {
  @Param({"100", "1000", "5000"})
  public int tests;

  private Path directory;
  private Store store;
  private CoverageMap map;

  @Setup
  public void setUp() throws IOException {
    directory = Files.createTempDirectory("frontrun-benchmark-store");
    store = new Store(directory);
    map = new Workload(tests).map();
    store.saveCoverage(map);
  }

  @TearDown
  public void tearDown() throws IOException {
    try (Stream<Path> paths = Files.walk(directory)) {
      paths.sorted(Comparator.reverseOrder()).forEach(path -> path.toFile().delete());
    }
  }

  @Benchmark
  public void save() throws IOException {
    store.saveCoverage(map);
  }

  @Benchmark
  public CoverageMap load() throws IOException {
    CoverageMap loaded = store.loadCoverage();
    if (loaded.tests().size() != tests) {
      throw new IllegalStateException("The coverage map lost tests.");
    }
    return loaded;
  }
}
