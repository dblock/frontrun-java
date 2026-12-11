package org.dblock.frontrun;

import java.util.concurrent.TimeUnit;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Level;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.TearDown;

/** The cost of the call that instrumented code makes at every line, inside and outside a test. */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@State(Scope.Thread)
public class ProbeBenchmark {
  private int id;
  private Recorder.Scope scope;

  @Setup
  public void setUp() {
    id = ClassRegistry.idOf("shop/Probe", "Probe.java");
    for (int line = 1; line <= 100; line++) {
      ClassRegistry.addLine(id, line);
    }
  }

  @Setup(Level.Iteration)
  public void begin() {
    scope = Recorder.begin();
  }

  @TearDown(Level.Iteration)
  public void end() {
    scope.end();
  }

  /** A line hit while a test is recording, which is a call on the test's own thread. */
  @Benchmark
  public void hitInATest() {
    Probes.hit(id, 42);
  }
}
