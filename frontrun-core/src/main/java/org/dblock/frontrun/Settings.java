package org.dblock.frontrun;

/**
 * What the user chose for one run.
 *
 * @param dir the data folder, or null for the default
 * @param only {@code likely} or {@code affected} to run only those tests, or null
 * @param record whether to record coverage and results
 * @param enabled whether Frontrun does anything at all
 */
public record Settings(String dir, String only, boolean record, boolean enabled) {
  /** Settings with Frontrun on. */
  public Settings(String dir, String only, boolean record) {
    this(dir, only, record, true);
  }

  /**
   * Reads the system properties {@code frontrun.dir}, {@code frontrun.only}, and {@code
   * frontrun.record}, then the environment.
   */
  public static Settings fromEnvironment() {
    return new Settings(
        read("frontrun.dir", "FRONTRUN_DIR"),
        read("frontrun.only", "FRONTRUN_ONLY"),
        !"0".equals(read("frontrun.record", "FRONTRUN_RECORD")),
        !"0".equals(read("frontrun.enabled", "FRONTRUN_ENABLED")));
  }

  private static String read(String property, String variable) {
    String value = System.getProperty(property);
    if (value == null || value.isBlank()) {
      value = System.getenv(variable);
    }
    return value == null || value.isBlank() ? null : value.strip();
  }
}
