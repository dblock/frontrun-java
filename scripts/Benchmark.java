import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;

/**
 * Builds the benchmarks and runs them with JMH.
 *
 * <p>Usage, from the repository root: {@code java scripts/Benchmark.java quick|full [regex]}.
 * {@code quick} runs the projects of 100 and 1,000 tests once, in about a minute, and {@code full}
 * runs 100, 1,000, and 5,000 tests with more iterations and two forks. The regex picks benchmarks
 * by name, such as {@code Plan}. The table of results goes to the console, and to the GitHub
 * Actions job summary when it exists.
 */
public class Benchmark {
  public static void main(String[] arguments) throws Exception {
    String profile = arguments.length > 0 ? arguments[0] : "";
    if (!profile.equals("quick") && !profile.equals("full")) {
      throw new IllegalArgumentException("Usage: Benchmark.java quick|full [regex].");
    }
    Path classpath = Files.createTempFile("frontrun-benchmark-classpath", ".txt");
    Path results = Path.of("frontrun-benchmarks/target/results.json");
    run(
        List.of(
            "mvn", "-B", "-q", "-pl", "frontrun-benchmarks", "-am", "package", "-DskipTests",
            "-Djacoco.skip=true", "dependency:build-classpath", "-Dmdep.outputFile=" + classpath));
    List<String> command =
        new ArrayList<>(
            List.of(
                "java",
                "-cp",
                "frontrun-benchmarks/target/classes" + java.io.File.pathSeparator + Files.readString(classpath).strip(),
                "org.openjdk.jmh.Main"));
    command.addAll(
        profile.equals("quick")
            ? List.of("-wi", "1", "-i", "2", "-w", "300ms", "-r", "300ms", "-f", "1", "-p", "tests=100,1000")
            : List.of("-wi", "3", "-i", "5", "-w", "1s", "-r", "1s", "-f", "2", "-p", "tests=100,1000,5000"));
    command.addAll(List.of("-rf", "json", "-rff", results.toString()));
    if (arguments.length > 1) {
      command.add(arguments[1]);
    }
    run(command);
    List<String> table = new ArrayList<>(List.of("java", "-cp", "frontrun-benchmarks/target/classes" + java.io.File.pathSeparator + Files.readString(classpath).strip(), "org.dblock.frontrun.Summary", results.toString()));
    String markdown = capture(table);
    System.out.println(markdown);
    String summary = System.getenv("GITHUB_STEP_SUMMARY");
    if (summary != null && !summary.isEmpty()) {
      Files.writeString(
          Path.of(summary),
          "## Benchmarks (" + profile + ")\n\n" + markdown,
          StandardOpenOption.CREATE,
          StandardOpenOption.APPEND);
    }
    Files.deleteIfExists(classpath);
  }

  private static void run(List<String> command) throws IOException, InterruptedException {
    Process process = new ProcessBuilder(command).inheritIO().start();
    if (process.waitFor() != 0) {
      throw new IllegalStateException(String.join(" ", command) + " failed.");
    }
  }

  private static String capture(List<String> command) throws IOException, InterruptedException {
    Process process = new ProcessBuilder(command).redirectError(ProcessBuilder.Redirect.INHERIT).start();
    String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
    if (process.waitFor() != 0) {
      throw new IllegalStateException(String.join(" ", command) + " failed.");
    }
    return output;
  }
}
