package org.dblock.frontrun;

/**
 * What the user chose for one run.
 *
 * @param dir the data folder, or null for the default
 * @param only {@code likely} or {@code affected} to run only those tests, or null
 * @param record whether to record coverage and results
 */
public record Settings(String dir, String only, boolean record) {
  /**
   * Reads the system properties {@code frontrun.dir}, {@code frontrun.only}, and {@code
   * frontrun.record}, then the environment.
   */
  public static Settings fromEnvironment() {
    return new Settings(
        read("frontrun.dir", "FRONTRUN_DIR"),
        read("frontrun.only", "FRONTRUN_ONLY"),
        !"0".equals(read("frontrun.record", "FRONTRUN_RECORD")));
  }

  private static String read(String property, String variable) {
    String value = System.getProperty(property);
    if (value == null || value.isBlank()) {
      value = System.getenv(variable);
    }
    return value == null || value.isBlank() ? null : value.strip();
  }
}
