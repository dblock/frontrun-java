package org.dblock.frontrun;

import java.util.List;
import java.util.concurrent.TimeUnit;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;

/** Connects changed lines to tests with the coverage map, then orders the tests. */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.MICROSECONDS)
@State(Scope.Benchmark)
public class PlanBenchmark {
  @Param({"100", "1000", "5000"})
  public int tests;

  private CoverageMap map;
  private Changes.Result changes;
  private History history;
  private List<TestRef> refs;
  private Impact impact;

  @Setup
  public void setUp() {
    Workload workload = new Workload(tests);
    map = workload.map();
    changes = workload.changes();
    history = workload.history();
    refs = workload.refs();
    impact = Impact.of(changes, map);
    if (impact.full() || impact.tests().isEmpty() || impact.tests().size() == tests) {
      throw new IllegalStateException("The changes should affect some, not all, of the tests.");
    }
  }

  @Benchmark
  public Impact impact() {
    return Impact.of(changes, map);
  }

  @Benchmark
  public List<TestRef> order() {
    return new Plan(impact, history, 5).order(refs);
  }

  @Benchmark
  public List<TestRef> select() {
    return new Plan(impact, history, 5).select(refs, 4);
  }
}
