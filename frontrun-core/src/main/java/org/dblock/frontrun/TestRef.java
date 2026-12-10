package org.dblock.frontrun;

/**
 * A test that a framework adapter hands to Frontrun.
 *
 * @param key a name that survives edits elsewhere in the file, such as {@code Class#method}
 * @param className the binary name of the class that holds the test, which names its source file
 */
public record TestRef(String key, String className) {
  /**
   * Returns the source path of the class, such as {@code org/example/ShopTest} for a nested class.
   */
  String sourceBase() {
    String name = className.replace('.', '/');
    int nested = name.indexOf('$');
    return nested < 0 ? name : name.substring(0, nested);
  }
}
