import java.io.IOException;
import java.util.List;

/**
 * Runs every lint check: Spotless on the Java code and the Markdown documents, then the check of
 * the documentation examples.
 *
 * <p>Usage, from the repository root: {@code java scripts/Lint.java}. Run {@code mvn
 * spotless:apply} to fix the formatting that Spotless reports.
 */
public class Lint {
  public static void main(String[] arguments) throws Exception {
    run(List.of("mvn", "-B", "-q", "spotless:check"));
    run(List.of("java", "scripts/CheckDocs.java"));
  }

  private static void run(List<String> command) throws IOException, InterruptedException {
    System.out.println("$ " + String.join(" ", command));
    int exit = new ProcessBuilder(command).inheritIO().start().waitFor();
    if (exit != 0) {
      System.exit(exit);
    }
  }
}
