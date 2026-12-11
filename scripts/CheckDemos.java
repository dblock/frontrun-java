import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Runs the steps in {@code demos/*}{@code /README.md} against a copy of the demos that uses the packed Frontrun artifacts, run from the
 * repository root.
 *
 * <p>Usage: {@code java scripts/CheckDemos.java}
 *
 * <ul>
 *   <li>A full run of a clean checkout passes.
 *   <li>After breaking the discount, {@code FRONTRUN_ONLY=likely} runs only the 4 tests that cover it.
 *   <li>A full run puts those tests first with JUnit Jupiter and TestNG, and keeps the order with JUnit 4.
 *   <li>After fixing it, a full run passes.
 *   <li>After renaming a test, {@code FRONTRUN_ONLY=likely} runs only the tests in that file.
 *   <li>Every message from Frontrun appears in the demo's README.
 * </ul>
 */
public class CheckDemos {
  private static final Set<String> COVERING =
      Set.of(
          "shop.CartTests.discountsLargeOrders",
          "shop.ReceiptTests.totalsWithDiscountAndTax",
          "shop.DiscountTests.takesTenPercentOffOrdersOf100",
          "shop.DiscountTests.takesTenPercentOffLargerOrders");

  /** What a run printed: the tests in the order they finished, and the messages from Frontrun. */
  private record Run(List<String> passed, List<String> failed, List<String> ran, List<String> messages) {}

  private static final List<String> PROBLEMS = new ArrayList<>();

  public static void main(String[] arguments) throws Exception {
    Path source = Path.of("demos").toAbsolutePath();
    Path root = Files.createTempDirectory("frontrun-demos");
    // Outside the copy, so that the copy's working tree stays clean.
    Path repository = Files.createTempDirectory("frontrun-demos-m2");
    try {
      Path feed = root.resolve("target/demo-feed");
      command(Path.of("."), Map.of(), "mvn", "-B", "-q", "deploy", "-DskipTests", "-DaltDeploymentRepository=local::file:" + feed);
      copy(source, root.resolve("demos"));
      Files.writeString(root.resolve(".gitignore"), Files.readString(Path.of(".gitignore")));
      git(root, "init", "-q", "-b", "master");
      git(root, "config", "user.email", "test@example.com");
      git(root, "config", "user.name", "Test");
      git(root, "config", "commit.gpgsign", "false");
      git(root, "add", "-A");
      git(root, "commit", "-q", "-m", "Add the demos.");

      for (String name : List.of("jupiter", "testng", "junit4")) {
        check(name, root, repository);
      }
    } finally {
      for (Path directory : List.of(root, repository)) {
        try (Stream<Path> paths = Files.walk(directory)) {
          paths.sorted(Comparator.reverseOrder()).forEach(path -> path.toFile().delete());
        }
      }
    }
    if (!PROBLEMS.isEmpty()) {
      PROBLEMS.forEach(problem -> System.err.println(problem));
      System.exit(1);
    }
    System.out.println("The demos do what their READMEs say.");
  }

  private static void check(String name, Path root, Path repository) throws Exception {
    Path directory = root.resolve("demos").resolve(name);
    String readme = Files.readString(Path.of("demos", name, "README.md"));
    Path discount = root.resolve("demos/shop/src/main/java/shop/Discount.java");
    Path tax = directory.resolve("src/test/java/shop/TaxTests.java");

    Run baseline = test(name, directory, repository, readme, Map.of());
    expect(name, baseline.passed().size() == 10 && baseline.failed().isEmpty(), "has 10 passing tests, but " + baseline.passed().size() + " passed and " + baseline.failed().size() + " failed");

    edit(discount, "valueOf(10))", "valueOf(5))");
    Run likely = test(name, directory, repository, readme, Map.of("FRONTRUN_ONLY", "likely"));
    expect(name, likely.messages().contains("frontrun: Running 4 of 10 tests."), "prints " + likely.messages() + " for the likely tests after breaking the discount");
    expect(name, likely.passed().isEmpty() && Set.copyOf(likely.failed()).equals(COVERING) && likely.ran().size() == 4, "runs " + likely.ran() + " as the likely tests after breaking the discount");

    Run all = test(name, directory, repository, readme, Map.of());
    expect(name, all.ran().size() == 10 && Set.copyOf(all.failed()).equals(COVERING), "runs " + all.ran() + " with the discount broken");
    if (name.equals("junit4")) {
      expect(name, all.ran().equals(baseline.ran()), "should keep its own order, but ran " + all.ran() + " after " + baseline.ran());
    } else if (name.equals("testng")) {
      expect(name, Set.copyOf(all.ran().subList(0, 4)).equals(COVERING), "should run the 4 covering tests first, but ran " + all.ran());
    } else {
      expect(name, COVERING.contains(all.ran().get(0)), "should start with a covering test, but ran " + all.ran());
      expect(name, all.ran().subList(8, 10).stream().allMatch(test -> test.startsWith("shop.TaxTests.")), "should end with the TaxTests, but ran " + all.ran());
    }

    git(root, "checkout", "-q", "--", "demos/shop");
    Run fixed = test(name, directory, repository, readme, Map.of());
    expect(name, fixed.passed().size() == 10 && fixed.failed().isEmpty(), "has 10 passing tests after the fix, but " + fixed.passed().size() + " passed and " + fixed.failed().size() + " failed");

    edit(tax, "chargesTheRate", "chargesEightPercent");
    Run renamed = test(name, directory, repository, readme, Map.of("FRONTRUN_ONLY", "likely"));
    expect(name, renamed.messages().contains("frontrun: Running 2 of 10 tests."), "prints " + renamed.messages() + " after renaming a test");
    expect(name, renamed.ran().size() == 2 && renamed.ran().stream().allMatch(test -> test.startsWith("shop.TaxTests.")), "runs " + renamed.ran() + " after renaming a test, not the two TaxTests");
    git(root, "checkout", "-q", "--", ".");
  }

  /** Runs the demo's tests with Maven and reads what its listener and Frontrun print. */
  private static Run test(String name, Path directory, Path repository, String readme, Map<String, String> environment) throws Exception {
    List<String> command = new ArrayList<>(List.of("mvn", "-B", "-Dmaven.repo.local=" + repository));
    // The copy is outside this repository, so it does not read .mvn/maven.config by itself.
    command.addAll(Files.readAllLines(Path.of(".mvn/maven.config")));
    command.add("test");
    List<String> passed = new ArrayList<>();
    List<String> failed = new ArrayList<>();
    List<String> ran = new ArrayList<>();
    List<String> messages = new ArrayList<>();
    for (String line : command(directory, environment, command.toArray(String[]::new))) {
      String text = line.strip();
      if (text.startsWith("passed shop.")) {
        passed.add(text.substring("passed ".length()));
        ran.add(text.substring("passed ".length()));
      } else if (text.startsWith("failed shop.")) {
        failed.add(text.substring("failed ".length()));
        ran.add(text.substring("failed ".length()));
      } else if (text.startsWith("frontrun:")) {
        messages.add(text);
      }
    }
    for (String message : messages) {
      expect(name, readme.contains(message), "prints \"" + message + "\", which is not in its README");
    }
    return new Run(passed, failed, ran, messages);
  }

  private static void expect(String name, boolean condition, String problem) {
    if (!condition) {
      PROBLEMS.add("The " + name + " demo " + problem + ".");
    }
  }

  private static void edit(Path file, String from, String to) throws IOException {
    String text = Files.readString(file);
    if (!text.contains(from)) {
      throw new IllegalStateException(file + " does not contain " + from + ".");
    }
    Files.writeString(file, text.replace(from, to));
  }

  private static void copy(Path from, Path to) throws IOException {
    try (Stream<Path> paths = Files.walk(from)) {
      for (Path path : (Iterable<Path>) paths::iterator) {
        String relative = from.relativize(path).toString();
        boolean skipped =
            relative.startsWith(".m2")
                || relative.contains("/target")
                || relative.endsWith(".gif")
                || relative.endsWith(".mp4");
        if (skipped) {
          continue;
        }
        Path target = to.resolve(relative);
        if (Files.isDirectory(path)) {
          Files.createDirectories(target);
        } else {
          Files.createDirectories(target.getParent());
          Files.copy(path, target, StandardCopyOption.REPLACE_EXISTING);
        }
      }
    }
  }

  private static void git(Path directory, String... arguments) throws Exception {
    List<String> command = new ArrayList<>(List.of("git"));
    command.addAll(List.of(arguments));
    command(directory, Map.of(), command.toArray(String[]::new));
  }

  /** Runs a command, returns its output lines, and fails unless it succeeds or only the tests failed. */
  private static List<String> command(Path directory, Map<String, String> environment, String... command) throws Exception {
    ProcessBuilder builder = new ProcessBuilder(command).directory(directory.toFile()).redirectErrorStream(true);
    builder.environment().putAll(new HashMap<>(environment));
    Process process = builder.start();
    List<String> lines = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8).lines().toList();
    int exit = process.waitFor();
    boolean testsFailed = lines.stream().anyMatch(line -> line.contains("Tests run:") && line.contains("Failures:"));
    if (exit != 0 && !(command[0].equals("mvn") && testsFailed)) {
      throw new IllegalStateException(String.join(" ", command) + " failed with " + exit + ":\n" + String.join("\n", lines));
    }
    return lines;
  }
}
