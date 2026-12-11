package org.dblock.frontrun;

import java.util.Map;
import java.util.SortedSet;
import java.util.concurrent.TimeUnit;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;

/** Records one test that runs 20 lines of each of 5 files, and collects what it ran. */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.MICROSECONDS)
@State(Scope.Thread)
public class RecorderBenchmark {
  private int[] ids;
  private int[] hits;

  @Setup
  public void setUp() {
    Workload workload = new Workload(100);
    ids = workload.ids();
    hits = workload.hits[0];
  }

  @Benchmark
  public Map<String, SortedSet<Integer>> recordATest() {
    Recorder.Scope scope = Recorder.begin();
    for (int packed : hits) {
      Probes.hit(ids[packed / 1000], packed % 1000);
    }
    Map<String, SortedSet<Integer>> lines = scope.end();
    if (lines.size() != Workload.FILES_PER_TEST) {
      throw new IllegalStateException("The test should have run 5 files, not " + lines.size());
    }
    return lines;
  }
}
