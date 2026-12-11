import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import java.util.zip.ZipFile;

/**
 * Checks the built artifacts the way a user installs them.
 *
 * <p>It publishes the artifacts once to a temporary feed, then builds a Maven project and a Gradle
 * project that depend on exactly those files. Each project records a run, changes a line, and checks
 * that Frontrun selects, and orders, the tests that cover the line.
 *
 * <p>Usage: {@code java scripts/CheckPackage.java [<junit version>]}, from the repository root.
 */
public class CheckPackage {
  private static final String JUNIT = System.getProperty("junit", "6.1.3");
  private static final String VERSION = "0.1.0-SNAPSHOT";

  private static final String SHOP =
      """
      package shop;

      public class Shop {
        public int price(int quantity) {
          return quantity * 10;
        }

        public int discount(int total) {
          return total > 100 ? total - 10 : total;
        }
      }
      """;

  private static final String PRICE_TEST =
      """
      package shop;

      import static org.junit.jupiter.api.Assertions.assertEquals;

      import org.junit.jupiter.api.Test;

      class PriceTest {
        @Test
        void pricesOne() {
          assertEquals(10, new Shop().price(1));
        }

        @Test
        void pricesTwo() {
          assertEquals(20, new Shop().price(2));
        }
      }
      """;

  private static final String DISCOUNT_TEST =
      """
      package shop;

      import static org.junit.jupiter.api.Assertions.assertEquals;

      import org.junit.jupiter.api.Test;

      class DiscountTest {
        @Test
        void discountsLargeTotals() {
          assertEquals(190, new Shop().discount(200));
        }

        @Test
        void keepsSmallTotals() {
          assertEquals(50, new Shop().discount(50));
        }
      }
      """;

  public static void main(String[] arguments) throws Exception {
    String junit = arguments.length > 0 ? arguments[0] : JUNIT;
    Path temporary = Files.createTempDirectory("frontrun-package");
    try {
      Path feed = temporary.resolve("feed");
      run(Path.of("."), Map.of(), "mvn", "-B", "-q", "deploy", "-DskipTests", "-DaltDeploymentRepository=local::file:" + feed);
      checkJars(feed);
      checkMaven(temporary.resolve("maven"), temporary.resolve("m2"), feed, junit);
      checkGradle(temporary.resolve("gradle"), temporary.resolve("gradle-home"), feed, junit);
      System.out.println("The packages work in Maven and Gradle projects on JUnit " + junit + ".");
    } finally {
      try (Stream<Path> paths = Files.walk(temporary)) {
        paths.sorted(Comparator.reverseOrder()).forEach(path -> path.toFile().delete());
      }
    }
  }

  private static void checkJars(Path feed) throws IOException {
    Path adapter = jar(feed, "frontrun-junit-jupiter");
    try (ZipFile zip = new ZipFile(adapter.toFile())) {
      for (String service :
          List.of(
              "META-INF/services/org.junit.platform.launcher.LauncherSessionListener",
              "META-INF/services/org.junit.platform.launcher.PostDiscoveryFilter",
              "META-INF/services/org.junit.platform.launcher.TestExecutionListener")) {
        require(zip.getEntry(service) != null, adapter.getFileName() + " lacks " + service + ".");
      }
    }
    try (ZipFile zip = new ZipFile(jar(feed, "frontrun-core").toFile())) {
      require(zip.getEntry("org/dblock/frontrun/Session.class") != null, "The core jar lacks Session.");
      require(
          zip.stream()
              .noneMatch(
                  entry ->
                      entry.getName().endsWith("Test.class")
                          || entry.getName().startsWith("org/dblock/fixture/")),
          "The core jar contains test classes.");
    }
  }

  private static Path jar(Path feed, String artifact) throws IOException {
    try (Stream<Path> files = Files.walk(feed.resolve("org/dblock").resolve(artifact))) {
      return files
          .filter(path -> path.getFileName().toString().endsWith(".jar"))
          .filter(path -> !path.getFileName().toString().contains("-sources"))
          .findFirst()
          .orElseThrow(() -> new IllegalStateException("No jar was published for " + artifact + "."));
    }
  }

  private static void checkMaven(Path project, Path repository, Path feed, String junit) throws Exception {
    writeProject(project);
    Files.writeString(
        project.resolve("pom.xml"),
        """
        <project xmlns="http://maven.apache.org/POM/4.0.0">
          <modelVersion>4.0.0</modelVersion>
          <groupId>example</groupId><artifactId>consumer</artifactId><version>1.0</version>
          <properties>
            <maven.compiler.release>17</maven.compiler.release>
            <project.build.sourceEncoding>UTF-8</project.build.sourceEncoding>
          </properties>
          <repositories>
            <repository>
              <id>feed</id><url>%s</url>
              <snapshots><enabled>true</enabled><updatePolicy>always</updatePolicy></snapshots>
            </repository>
          </repositories>
          <dependencyManagement><dependencies><dependency>
            <groupId>org.junit</groupId><artifactId>junit-bom</artifactId><version>%s</version>
            <type>pom</type><scope>import</scope>
          </dependency></dependencies></dependencyManagement>
          <dependencies>
            <dependency><groupId>org.junit.jupiter</groupId><artifactId>junit-jupiter</artifactId><scope>test</scope></dependency>
            <dependency><groupId>org.dblock</groupId><artifactId>frontrun-junit-jupiter</artifactId><version>%s</version><scope>test</scope></dependency>
          </dependencies>
          <build><plugins><plugin>
            <artifactId>maven-surefire-plugin</artifactId><version>3.6.1</version>
          </plugin></plugins></build>
        </project>
        """
            .formatted(feed.toUri(), junit, VERSION));
    List<String> command = List.of("mvn", "-B", "-U", "-Dmaven.repo.local=" + repository, "test");
    checkTool("Maven", project, project.resolve("target/frontrun"), command, Map.of(), line -> line.contains("Running shop."), line -> line.replaceAll(".*Running shop\\.", ""));
  }

  private static void checkGradle(Path project, Path home, Path feed, String junit) throws Exception {
    writeProject(project);
    Files.writeString(project.resolve("settings.gradle"), "rootProject.name = 'consumer'\n");
    Files.writeString(
        project.resolve("build.gradle"),
        """
        plugins { id 'java' }
        repositories { maven { url '%s' }; mavenCentral() }
        java { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
        dependencies {
          testImplementation platform('org.junit:junit-bom:%s')
          testImplementation 'org.junit.jupiter:junit-jupiter'
          testRuntimeOnly 'org.junit.platform:junit-platform-launcher'
          testImplementation 'org.dblock:frontrun-junit-jupiter:%s'
        }
        test {
          useJUnitPlatform()
          testLogging { events 'started'; showStandardStreams = true }
        }
        """
            .formatted(feed.toUri(), junit, VERSION));
    List<String> command = List.of("gradle", "--no-daemon", "--refresh-dependencies", "--console=plain", "test");
    checkTool("Gradle", project, project.resolve("build/frontrun"), command, Map.of("GRADLE_USER_HOME", home.toString()), line -> line.contains(" > ") && line.endsWith("STARTED"), line -> line.replaceAll(" > .*", ""));
  }

  /** Records a run, changes a line, and checks the selection and the order. */
  private static void checkTool(
      String tool,
      Path project,
      Path data,
      List<String> command,
      Map<String, String> environment,
      java.util.function.Predicate<String> isTest,
      java.util.function.UnaryOperator<String> className)
      throws Exception {
    git(project, "init", "-q", "-b", "master");
    git(project, "config", "user.email", "test@example.com");
    git(project, "config", "user.name", "Test");
    git(project, "config", "commit.gpgsign", "false");
    git(project, "add", "-A");
    git(project, "commit", "-q", "-m", "Baseline.");

    List<String> recorded = run(project, environment, command.toArray(String[]::new));
    require(testsRun(recorded) == 4, tool + " did not run the four tests: " + recorded);
    for (String file : List.of("baseline.json", "coverage.json.gz", "history.json")) {
      require(Files.exists(data.resolve(file)), tool + " did not write " + file + " in " + data + ".");
    }

    Path shop = project.resolve("src/main/java/shop/Shop.java");
    Files.writeString(shop, SHOP.replace("total - 10", "total - 20"));

    Map<String, String> only = new java.util.HashMap<>(environment);
    only.put("FRONTRUN_ONLY", "affected");
    List<String> selected = runAllowingFailure(project, only, command.toArray(String[]::new));
    List<String> tests = started(selected, isTest);
    require(testsRun(selected) == 2, tool + " should run the two Discount tests: " + selected);
    require(tests.stream().allMatch(test -> className.apply(test).startsWith("DiscountTest")), tool + " ran " + tests + ".");
    require(
        selected.stream().anyMatch(line -> line.contains("frontrun: Running 2 of 4 tests.")),
        tool + " did not report the selection.");

    List<String> ordered = runAllowingFailure(project, environment, command.toArray(String[]::new));
    List<String> all = started(ordered, isTest);
    require(testsRun(ordered) == 4, tool + " should run all four tests: " + ordered);
    require(className.apply(all.get(0)).startsWith("DiscountTest"), tool + " ran " + all + ", not DiscountTest first.");
  }

  /** Counts the tests a run reports: Maven's summary line, or Gradle's started tests. */
  private static int testsRun(List<String> output) {
    int started = 0;
    int summary = -1;
    java.util.regex.Pattern total = java.util.regex.Pattern.compile("Tests run: (\\d+), Failures: \\d+, Errors: \\d+, Skipped: \\d+$");
    for (String line : output) {
      java.util.regex.Matcher matcher = total.matcher(line.strip());
      if (matcher.find()) {
        summary = Integer.parseInt(matcher.group(1));
      }
      if (line.strip().endsWith(" STARTED")) {
        started++;
      }
    }
    return summary >= 0 ? summary : started;
  }

  private static List<String> started(List<String> output, java.util.function.Predicate<String> isTest) {
    return output.stream().map(String::strip).filter(isTest).toList();
  }

  private static void writeProject(Path project) throws IOException {
    write(project.resolve("src/main/java/shop/Shop.java"), SHOP);
    write(project.resolve("src/test/java/shop/PriceTest.java"), PRICE_TEST);
    write(project.resolve("src/test/java/shop/DiscountTest.java"), DISCOUNT_TEST);
    write(project.resolve(".gitignore"), "target/\nbuild/\n.gradle/\n");
  }

  private static void write(Path file, String content) throws IOException {
    Files.createDirectories(file.getParent());
    Files.writeString(file, content);
  }

  private static void git(Path directory, String... arguments) throws Exception {
    List<String> command = new ArrayList<>(List.of("git"));
    command.addAll(List.of(arguments));
    run(directory, Map.of(), command.toArray(String[]::new));
  }

  private static List<String> run(Path directory, Map<String, String> environment, String... command) throws Exception {
    Result result = start(directory, environment, command);
    require(result.exit == 0, String.join(" ", command) + " failed:\n" + String.join("\n", result.lines));
    return result.lines;
  }

  private static List<String> runAllowingFailure(Path directory, Map<String, String> environment, String... command) throws Exception {
    return start(directory, environment, command).lines;
  }

  private record Result(int exit, List<String> lines) {}

  private static Result start(Path directory, Map<String, String> environment, String... command) throws Exception {
    ProcessBuilder builder = new ProcessBuilder(command).directory(directory.toFile()).redirectErrorStream(true);
    builder.environment().putAll(environment);
    Process process = builder.start();
    List<String> lines = new ArrayList<>(new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8).lines().toList());
    return new Result(process.waitFor(), lines);
  }

  private static void require(boolean condition, String message) {
    if (!condition) {
      throw new IllegalStateException(message);
    }
  }
}
