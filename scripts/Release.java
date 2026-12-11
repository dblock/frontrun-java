import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Edits the files a release changes, so the release workflow and its check use the same code.
 *
 * <p>Usage, from the repository root: {@code java scripts/Release.java prepare} turns the {@code
 * -SNAPSHOT} version into the release, dates its changelog section and updates the README
 * snippets, and prints the release version. {@code java scripts/Release.java next} moves to the
 * next patch {@code -SNAPSHOT} with a new changelog section, and prints that version. {@code java
 * scripts/Release.java check} runs both in a temporary copy of the repository and verifies the
 * result.
 */
public class Release {
  private static final Pattern PARENT =
      Pattern.compile("<artifactId>frontrun-parent</artifactId>\\s*<version>([^<]+)</version>");
  private static final String PLACEHOLDER = "- Your contribution here.\n";
  private static final List<String> POMS =
      List.of(
          "pom.xml",
          "frontrun-core/pom.xml",
          "frontrun-junit-jupiter/pom.xml",
          "frontrun-testng/pom.xml",
          "frontrun-benchmarks/pom.xml");

  public static void main(String[] arguments) throws Exception {
    String command = arguments.length == 1 ? arguments[0] : "";
    switch (command) {
      case "prepare" -> System.out.println(prepare(Path.of("."), LocalDate.now()));
      case "next" -> System.out.println(next(Path.of(".")));
      case "check" -> check();
      default -> throw new IllegalArgumentException("Usage: Release.java prepare|next|check.");
    }
  }

  static String version(Path root) throws IOException {
    Matcher matcher = PARENT.matcher(Files.readString(root.resolve("pom.xml")));
    if (!matcher.find()) {
      throw new IllegalStateException("The root pom has no version.");
    }
    return matcher.group(1);
  }

  static String prepare(Path root, LocalDate today) throws IOException {
    String current = version(root);
    if (!current.endsWith("-SNAPSHOT")) {
      throw new IllegalStateException("The version " + current + " is not a -SNAPSHOT version.");
    }
    String release = current.substring(0, current.length() - "-SNAPSHOT".length());
    Path changelog = root.resolve("CHANGELOG.md");
    String text = Files.readString(changelog);
    String heading = "## " + release + " (Next)\n";
    if (!text.contains(heading)) {
      throw new IllegalStateException("CHANGELOG.md has no section " + heading.strip() + ".");
    }
    if (!text.contains(PLACEHOLDER)) {
      throw new IllegalStateException("CHANGELOG.md has no placeholder entry to remove.");
    }
    String dated = "## " + release + " (" + today.toString().replace('-', '/') + ")\n";
    Files.writeString(changelog, text.replace(heading, dated).replace(PLACEHOLDER, ""));
    setVersion(root, current, release);
    setReadme(root, release);
    return release;
  }

  static String next(Path root) throws IOException {
    String current = version(root);
    if (current.endsWith("-SNAPSHOT")) {
      throw new IllegalStateException("The version " + current + " is not a release version.");
    }
    String[] parts = current.split("\\.");
    String next = parts[0] + "." + parts[1] + "." + (Integer.parseInt(parts[2]) + 1) + "-SNAPSHOT";
    Path changelog = root.resolve("CHANGELOG.md");
    String text = Files.readString(changelog);
    String top = "# Changelog\n\n";
    if (!text.startsWith(top)) {
      throw new IllegalStateException("CHANGELOG.md does not start with the title.");
    }
    String section = "## " + next.replace("-SNAPSHOT", "") + " (Next)\n\n" + PLACEHOLDER + "\n";
    Files.writeString(changelog, top + section + text.substring(top.length()));
    setVersion(root, current, next);
    return next;
  }

  private static void setVersion(Path root, String from, String to) throws IOException {
    String old = "<version>" + from + "</version>";
    for (String name : POMS) {
      Path pom = root.resolve(name);
      String text = Files.readString(pom);
      if (!text.contains(old)) {
        throw new IllegalStateException(name + " does not declare " + from + ".");
      }
      Files.writeString(pom, text.replace(old, "<version>" + to + "</version>"));
    }
  }

  private static void setReadme(Path root, String release) throws IOException {
    Path readme = root.resolve("README.md");
    String text = Files.readString(readme);
    text =
        Pattern.compile("(<artifactId>frontrun-[a-z-]+</artifactId>\\s*<version>)[^<]+(</version>)")
            .matcher(text)
            .replaceAll("$1" + release + "$2");
    text =
        Pattern.compile("(org\\.dblock:frontrun-[a-z-]+:)[^'\\s]+")
            .matcher(text)
            .replaceAll("$1" + release);
    Files.writeString(readme, text);
  }

  /** Runs a release and the next development version in a temporary copy of the repository. */
  private static void check() throws Exception {
    Path copy = Files.createTempDirectory("frontrun-release");
    try {
      for (String file : gitFiles()) {
        Path target = copy.resolve(file);
        Files.createDirectories(target.getParent());
        Files.copy(Path.of(file), target);
      }
      String snapshot = version(copy);
      String release = prepare(copy, LocalDate.of(2030, 1, 2));
      require(release.equals(snapshot.replace("-SNAPSHOT", "")), "The release version is wrong.");
      for (String name : POMS) {
        String text = Files.readString(copy.resolve(name));
        require(!text.contains("-SNAPSHOT"), name + " still has a snapshot version.");
        require(text.contains("<version>" + release + "</version>"), name + " has no release.");
      }
      String changelog = Files.readString(copy.resolve("CHANGELOG.md"));
      require(changelog.contains("## " + release + " (2030/01/02)\n"), "The section is not dated.");
      require(!changelog.contains(PLACEHOLDER), "The placeholder is still there.");
      String readme = Files.readString(copy.resolve("README.md"));
      require(readme.contains("frontrun-junit-jupiter:" + release + "'"), "README has no release.");
      require(readme.contains("<version>" + release + "</version>"), "README has no release.");

      String next = next(copy);
      require(next.endsWith("-SNAPSHOT"), "The next version is not a snapshot.");
      require(!next.equals(snapshot), "The next version did not move.");
      changelog = Files.readString(copy.resolve("CHANGELOG.md"));
      require(
          changelog.startsWith(
              "# Changelog\n\n## " + next.replace("-SNAPSHOT", "") + " (Next)\n\n" + PLACEHOLDER),
          "The next section is missing.");
      require(changelog.contains("## " + release + " (2030/01/02)\n"), "The release is gone.");
      System.out.println("The release script moves " + snapshot + " to " + release + " and " + next + ".");
    } finally {
      try (Stream<Path> paths = Files.walk(copy)) {
        paths.sorted(Comparator.reverseOrder()).forEach(path -> path.toFile().delete());
      }
    }
  }

  private static List<String> gitFiles() throws Exception {
    Process process = new ProcessBuilder("git", "ls-files").redirectErrorStream(true).start();
    String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
    require(process.waitFor() == 0, "git ls-files failed.");
    return output.lines().filter(line -> !line.isBlank() && Files.isRegularFile(Path.of(line))).toList();
  }

  private static void require(boolean condition, String message) {
    if (!condition) {
      throw new IllegalStateException(message);
    }
  }
}
