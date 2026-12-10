package org.dblock.frontrun;

/** The static entry point that instrumented code calls at each source line. */
public final class Probes {
  private Probes() {}

  /**
   * Records that a line ran.
   *
   * @param classId the id that {@link ClassRegistry} gave the class
   * @param line the source line
   */
  public static void hit(int classId, int line) {
    Recorder.record(classId, line);
  }
}
