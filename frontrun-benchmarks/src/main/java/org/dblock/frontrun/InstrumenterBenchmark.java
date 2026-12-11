package org.dblock.frontrun;

import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.TimeUnit;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;

/** Rewrites the line numbers of a class to call probes, as the agent does when a class loads. */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.MICROSECONDS)
@State(Scope.Benchmark)
public class InstrumenterBenchmark {
  /** A small class and a large one, both from Frontrun itself. */
  @Param({"Probes", "Session", "Changes"})
  public String type;

  private byte[] bytes;

  @Setup
  public void setUp() throws IOException {
    try (InputStream in =
        InstrumenterBenchmark.class.getResourceAsStream(
            "/org/dblock/frontrun/" + type + ".class")) {
      bytes = in.readAllBytes();
    }
  }

  @Benchmark
  public byte[] instrument() {
    return Instrumenter.instrument(bytes);
  }
}
