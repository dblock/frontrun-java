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
  private static final String TESTNG = System.getProperty("testng", "7.12.0");
  private static final String VERSION = projectVersion();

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

  private static final String PRICE_BODY =
      """
        @Test
        @@void pricesOne() {
          print();
          assertEquals(10, new Shop().price(1));
        }

        @Test
        @@void pricesTwo() {
          print();
          assertEquals(20, new Shop().price(2));
        }
      """;

  private static final String DISCOUNT_BODY =
      """
        @Test
        @@void discountsLargeTotals() {
          print();
          assertEquals(190, new Shop().discount(200));
        }

        @Test
        @@void keepsSmallTotals() {
          print();
          assertEquals(50, new Shop().discount(50));
        }
      """;

  /** Builds a test class that prints its name when a test starts, for the TestNG checks. */
  private static String testSource(String name, String body, String framework) {
    String imports =
        switch (framework) {
          case "testng" -> "import static org.testng.Assert.assertEquals;\n\nimport org.testng.annotations.Test;\n";
          case "junit4" -> "import static org.junit.Assert.assertEquals;\n\nimport org.junit.Test;\n";
          default -> "import static org.junit.jupiter.api.Assertions.assertEquals;\n\nimport org.junit.jupiter.api.Test;\n";
        };
    String visibility = framework.equals("jupiter") ? "" : "public ";
    String print = "private static void print() { System.out.println(\"RAN " + name + "\"); }\n";
    return "package shop;\n\n"
        + imports
        + "\n"
        + visibility
        + "class "
        + name
        + " {\n"
        + "  "
        + print.replace("private static void", "static void")
        + body.replace("@@", visibility.isEmpty() ? "" : "public ").replace("print", "print")
        + "}\n";
  }

  /** Reads the version of the repository from its root pom, so a release is checked as itself. */
  private static String projectVersion() {
    try {
      java.util.regex.Matcher matcher =
          java.util.regex.Pattern.compile("<artifactId>frontrun-parent</artifactId>\\s*<version>([^<]+)</version>")
              .matcher(Files.readString(Path.of("pom.xml")));
      if (!matcher.find()) {
        throw new IllegalStateException("The root pom has no version.");
      }
      return matcher.group(1);
    } catch (IOException e) {
      throw new IllegalStateException("The root pom cannot be read.", e);
    }
  }

  public static void main(String[] arguments) throws Exception {
    String junit = arguments.length > 0 ? arguments[0] : JUNIT;
    String testng = arguments.length > 1 ? arguments[1] : TESTNG;
    Path temporary = Files.createTempDirectory("frontrun-package");
    try {
      Path feed = temporary.resolve("feed");
      run(Path.of("."), Map.of(), "mvn", "-B", "-q", "deploy", "-DskipTests", "-DaltDeploymentRepository=local::file:" + feed);
      checkJars(feed);
      checkMaven(temporary.resolve("maven"), temporary.resolve("m2"), feed, junit, null);
      checkGradle(temporary.resolve("gradle"), temporary.resolve("gradle-home"), feed, junit, null);
      checkMaven(temporary.resolve("maven-testng"), temporary.resolve("m2"), feed, junit, testng);
      checkGradle(temporary.resolve("gradle-testng"), temporary.resolve("gradle-home"), feed, junit, testng);
      checkMavenVintage(temporary.resolve("maven-vintage"), temporary.resolve("m2"), feed, junit);
      System.out.println(
          "The packages work in Maven and Gradle projects, and in a Maven project with only JUnit 4, on JUnit "
              + junit
              + " and TestNG "
              + testng
              + ".");
    } finally {
      try (Stream<Path> paths = Files.walk(temporary)) {
        paths.sorted(Comparator.reverseOrder()).forEach(path -> path.toFile().delete());
      }
    }
  }

  private static void checkJars(Path feed) throws IOException {
    Path testng = jar(feed, "frontrun-testng");
    try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(testng.toFile())) {
      require(
          zip.getEntry("META-INF/services/org.testng.ITestNGListener") != null,
          "The TestNG jar has no listener registration.");
      require(
          zip.stream().noneMatch(entry -> entry.getName().contains("Test.class")),
          "The TestNG jar contains test classes.");
    }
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
    try (Stream<Path> files = Files.walk(feed.resolve("org/dblock/frontrun").resolve(artifact))) {
      return files
          .filter(path -> path.getFileName().toString().endsWith(".jar"))
          .filter(path -> !path.getFileName().toString().contains("-sources"))
          .findFirst()
          .orElseThrow(() -> new IllegalStateException("No jar was published for " + artifact + "."));
    }
  }

  private static void checkMaven(Path project, Path repository, Path feed, String junit, String testng) throws Exception {
    writeProject(project, testng != null ? "testng" : "jupiter");
    writePom(project, feed, junit, mavenDependencies(testng));
    List<String> command = mavenCommand(repository);
    if (testng != null) {
      checkTool("Maven with TestNG", project, project.resolve("target/frontrun"), command, Map.of(), isPrint(), withoutPrint(), true, true);
      return;
    }
    checkTool("Maven", project, project.resolve("target/frontrun"), command, Map.of(), line -> line.contains("Running shop."), line -> line.replaceAll(".*Running shop\\.", ""), false, true);
  }

  /**
   * Checks a project that has only JUnit 4 and the Vintage engine, with no Jupiter. Frontrun records
   * and selects its tests, but cannot reorder them, because the Platform has no hook for that.
   */
  private static void checkMavenVintage(Path project, Path repository, Path feed, String junit) throws Exception {
    writeProject(project, "junit4");
    writePom(project, feed, junit, VINTAGE_DEPENDENCIES);
    checkTool("Maven with the Vintage engine", project, project.resolve("target/frontrun"), mavenCommand(repository), Map.of(), line -> line.contains("Running shop."), line -> line.replaceAll(".*Running shop\\.", ""), false, false);
  }

  private static List<String> mavenCommand(Path repository) {
    List<String> command = new ArrayList<>(List.of("mvn", "-B", "-U", "-Dmaven.repo.local=" + repository));
    command.add("test");
    return command;
  }

  private static void writePom(Path project, Path feed, String junit, String dependencies) throws IOException {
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
            %s
          </dependencies>
          <build><plugins><plugin>
            <artifactId>maven-surefire-plugin</artifactId><version>3.6.1</version>
          </plugin></plugins></build>
        </project>
        """
            .formatted(feed.toUri(), junit, dependencies));
  }

  private static void checkGradle(Path project, Path home, Path feed, String junit, String testng) throws Exception {
    writeProject(project, testng != null ? "testng" : "jupiter");
    Files.writeString(project.resolve("settings.gradle"), "rootProject.name = 'consumer'\n");
    Files.writeString(
        project.resolve("build.gradle"),
        """
        plugins { id 'java' }
        repositories { maven { url '%s' }; mavenCentral() }
        java { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
        dependencies {
          testImplementation platform('org.junit:junit-bom:%s')
          %s
        }
        test {
          %s
          testLogging { events 'started'; showStandardStreams = true }
        }
        """
            .formatted(feed.toUri(), junit, gradleDependencies(testng), testng == null ? "useJUnitPlatform()" : "useTestNG()"));
    List<String> command = new ArrayList<>(List.of("gradle", "--no-daemon", "--refresh-dependencies", "--console=plain"));
    // An init script can make the build download from a mirror of Maven Central. An empty value counts as unset.
    String init = System.getenv("CHECK_PACKAGE_GRADLE_INIT");
    if (init != null && !init.isEmpty()) {
      command.addAll(List.of("-I", init));
    }
    command.add("test");
    Map<String, String> environment = Map.of("GRADLE_USER_HOME", home.toString());
    if (testng != null) {
      checkTool("Gradle with TestNG", project, project.resolve("build/frontrun"), command, environment, isPrint(), withoutPrint(), true, true);
      return;
    }
    checkTool("Gradle", project, project.resolve("build/frontrun"), command, environment, line -> line.contains(" > ") && line.endsWith("STARTED"), line -> line.replaceAll(" > .*", ""), false, true);
  }

  private static final String VINTAGE_DEPENDENCIES =
      "<dependency><groupId>junit</groupId><artifactId>junit</artifactId><version>4.13.2</version><scope>test</scope></dependency>\n"
          + "    <dependency><groupId>org.junit.vintage</groupId><artifactId>junit-vintage-engine</artifactId><scope>test</scope></dependency>\n"
          + "    <dependency><groupId>org.dblock.frontrun</groupId><artifactId>frontrun-junit-jupiter</artifactId><version>"
          + VERSION
          + "</version><scope>test</scope></dependency>";

  private static String mavenDependencies(String testng) {
    
    if (testng == null) {
      return "<dependency><groupId>org.junit.jupiter</groupId><artifactId>junit-jupiter</artifactId><scope>test</scope></dependency>\n"
          + "    <dependency><groupId>org.dblock.frontrun</groupId><artifactId>frontrun-junit-jupiter</artifactId><version>"
          + VERSION
          + "</version><scope>test</scope></dependency>";
    }
    return "<dependency><groupId>org.testng</groupId><artifactId>testng</artifactId><version>"
        + testng
        + "</version><scope>test</scope></dependency>\n"
        + "    <dependency><groupId>org.dblock.frontrun</groupId><artifactId>frontrun-testng</artifactId><version>"
        + VERSION
        + "</version><scope>test</scope></dependency>";
  }

  private static String gradleDependencies(String testng) {
    if (testng == null) {
      return "testImplementation 'org.junit.jupiter:junit-jupiter'\n"
          + "  testRuntimeOnly 'org.junit.platform:junit-platform-launcher'\n"
          + "  testImplementation 'org.dblock.frontrun:frontrun-junit-jupiter:"
          + VERSION
          + "'";
    }
    return "testImplementation 'org.testng:testng:" + testng + "'\n  testImplementation 'org.dblock.frontrun:frontrun-testng:" + VERSION + "'";
  }

  private static java.util.function.Predicate<String> isPrint() {
    return line -> line.strip().startsWith("RAN ");
  }

  private static java.util.function.UnaryOperator<String> withoutPrint() {
    return line -> line.strip().substring("RAN ".length());
  }

  /** Records a run, changes a line, and checks the selection and the order. */
  private static void checkTool(
      String tool,
      Path project,
      Path data,
      List<String> command,
      Map<String, String> environment,
      java.util.function.Predicate<String> isTest,
      java.util.function.UnaryOperator<String> className,
      boolean byPrints,
      boolean reorders)
      throws Exception {
    git(project, "init", "-q", "-b", "master");
    git(project, "config", "user.email", "test@example.com");
    git(project, "config", "user.name", "Test");
    git(project, "config", "commit.gpgsign", "false");
    git(project, "add", "-A");
    git(project, "commit", "-q", "-m", "Baseline.");

    List<String> recorded = run(project, environment, command.toArray(String[]::new));
    require(testsRun(recorded, isTest, byPrints) == 4, tool + " did not run the four tests: " + recorded);
    for (String file : List.of("baseline.json", "coverage.json.gz", "history.json")) {
      require(Files.exists(data.resolve(file)), tool + " did not write " + file + " in " + data + ".");
    }

    Path shop = project.resolve("src/main/java/shop/Shop.java");
    Files.writeString(shop, SHOP.replace("total - 10", "total - 20"));

    Map<String, String> only = new java.util.HashMap<>(environment);
    only.put("FRONTRUN_ONLY", "affected");
    List<String> selected = runAllowingFailure(project, only, command.toArray(String[]::new));
    List<String> tests = started(selected, isTest);
    require(testsRun(selected, isTest, byPrints) == 2, tool + " should run the two Discount tests: " + selected);
    require(tests.stream().allMatch(test -> className.apply(test).startsWith("DiscountTest")), tool + " ran " + tests + ".");
    require(
        selected.stream().anyMatch(line -> line.contains("frontrun: Running 2 of 4 tests.")),
        tool + " did not report the selection.");

    if (!reorders) {
      return;
    }
    List<String> ordered = runAllowingFailure(project, environment, command.toArray(String[]::new));
    List<String> all = started(ordered, isTest);
    require(testsRun(ordered, isTest, byPrints) == 4, tool + " should run all four tests: " + ordered);
    require(className.apply(all.get(0)).startsWith("DiscountTest"), tool + " ran " + all + ", not DiscountTest first.");
  }

  /** Counts the tests a run reports: Maven's summary line, or Gradle's started tests. */
  private static int testsRun(List<String> output, java.util.function.Predicate<String> isTest, boolean byPrints) {
    if (byPrints) {
      return started(output, isTest).size();
    }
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

  private static void writeProject(Path project, String framework) throws IOException {
    write(project.resolve("src/main/java/shop/Shop.java"), SHOP);
    write(project.resolve("src/test/java/shop/PriceTest.java"), testSource("PriceTest", PRICE_BODY, framework));
    write(project.resolve("src/test/java/shop/DiscountTest.java"), testSource("DiscountTest", DISCOUNT_BODY, framework));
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
