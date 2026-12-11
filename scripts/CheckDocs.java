import java.io.IOException;
import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import javax.xml.parsers.DocumentBuilderFactory;
import org.xml.sax.InputSource;

/**
 * Checks the code examples and the settings that the Markdown documents mention.
 *
 * <p>Usage, from the repository root: {@code java scripts/CheckDocs.java}. It checks that:
 *
 * <ul>
 *   <li>every {@code xml} block is well-formed;
 *   <li>the install snippets name modules of this repository, at the next release or the latest
 *       one;
 *   <li>every {@code java scripts/<name>.java} command names a script that exists;
 *   <li>every {@code FRONTRUN_*} variable, {@code frontrun.*} property, and {@code frontrun.json}
 *       file name that a document mentions appears in the source code.
 * </ul>
 */
public class CheckDocs {
  private static final List<String> DOCUMENTS = documents();
  private static final Pattern FENCE = Pattern.compile("(?ms)^```(\\w*)\\n(.*?)^```$");
  private static final Pattern SCRIPT = Pattern.compile("java scripts/(\\w+\\.java)");
  private static final Pattern SETTING =
      Pattern.compile("FRONTRUN_[A-Z]+|frontrun\\.(?:dir|only|record|enabled|json)\\b");

  private static List<String> documents() {
    List<String> documents =
        new ArrayList<>(
            List.of("README.md", "DESIGN.md", "CONTRIBUTING.md", "AGENTS.md", "RELEASING.md"));
    documents.add("demos/README.md");
    for (String directory : List.of("docs", "demos/jupiter", "demos/testng", "demos/junit4")) {
      try (Stream<Path> pages = Files.list(Path.of(directory))) {
        pages.map(Path::toString).filter(page -> page.endsWith(".md")).sorted().forEach(documents::add);
      } catch (java.io.IOException e) {
        throw new java.io.UncheckedIOException(e);
      }
    }
    return documents;
  }

  public static void main(String[] arguments) throws Exception {
    List<String> problems = new ArrayList<>();
    List<String> versions = versions();
    List<String> modules = modules();
    String source = sources();
    for (String document : DOCUMENTS) {
      String text = Files.readString(Path.of(document));
      Matcher fence = FENCE.matcher(text);
      while (fence.find()) {
        String language = fence.group(1);
        String body = fence.group(2);
        String where = document + " line " + (text.substring(0, fence.start()).split("\n").length + 1);
        if (language.equals("xml")) {
          checkXml(body, where, versions, modules, problems);
        }
        if (language.equals("groovy")) {
          checkGradle(body, where, versions, modules, problems);
        }
      }
      Matcher script = SCRIPT.matcher(text);
      while (script.find()) {
        if (!Files.exists(Path.of("scripts", script.group(1)))) {
          problems.add(document + " runs scripts/" + script.group(1) + ", which does not exist.");
        }
      }
      Matcher setting = SETTING.matcher(text);
      while (setting.find()) {
        String name = setting.group();
        if (!source.contains(name.equals("frontrun.json") ? "frontrun.json" : name)) {
          problems.add(document + " mentions " + name + ", which the code does not use.");
        }
      }
    }
    if (!problems.isEmpty()) {
      problems.forEach(System.err::println);
      System.exit(1);
    }
    System.out.println("The documentation examples and settings match the code.");
  }

  private static void checkXml(
      String body, String where, List<String> versions, List<String> modules, List<String> problems)
      throws Exception {
    try {
      javax.xml.parsers.DocumentBuilder parser = DocumentBuilderFactory.newInstance().newDocumentBuilder();
      parser.setErrorHandler(null);
      parser.parse(new InputSource(new StringReader(body)));
    } catch (org.xml.sax.SAXException e) {
      problems.add(where + " is not well-formed XML: " + e.getMessage());
      return;
    }
    Matcher artifact =
        Pattern.compile("<artifactId>([^<]+)</artifactId>\\s*<version>([^<]+)</version>").matcher(body);
    while (artifact.find()) {
      checkCoordinates(where, artifact.group(1), artifact.group(2), versions, modules, problems);
    }
  }

  private static void checkGradle(
      String body, String where, List<String> versions, List<String> modules, List<String> problems) {
    Matcher dependency = Pattern.compile("org\\.dblock:([\\w-]+):([^'\"\\s]+)").matcher(body);
    while (dependency.find()) {
      checkCoordinates(where, dependency.group(1), dependency.group(2), versions, modules, problems);
    }
  }

  private static void checkCoordinates(
      String where,
      String artifact,
      String found,
      List<String> versions,
      List<String> modules,
      List<String> problems) {
    if (!modules.contains(artifact)) {
      problems.add(where + " installs " + artifact + ", which is not a module of this repository.");
    }
    if (!versions.contains(found)) {
      problems.add(where + " installs " + artifact + " " + found + ", not one of " + versions + ".");
    }
  }

  /**
   * The versions an install snippet may show: the next release, which is the root pom's version
   * without {@code -SNAPSHOT}, and the latest release the changelog dates.
   */
  private static List<String> versions() throws IOException {
    List<String> versions = new ArrayList<>(List.of(nextRelease()));
    Matcher released =
        Pattern.compile("(?m)^## (\\S+) \\(\\d{4}/\\d{2}/\\d{2}\\)$")
            .matcher(Files.readString(Path.of("CHANGELOG.md")));
    if (released.find()) {
      versions.add(released.group(1));
    }
    return versions;
  }

  private static String nextRelease() throws IOException {
    Matcher matcher =
        Pattern.compile("<artifactId>frontrun-parent</artifactId>\\s*<version>([^<]+)</version>")
            .matcher(Files.readString(Path.of("pom.xml")));
    if (!matcher.find()) {
      throw new IllegalStateException("The root pom has no version.");
    }
    return matcher.group(1).replace("-SNAPSHOT", "");
  }

  private static List<String> modules() throws IOException {
    Matcher matcher = Pattern.compile("<module>([^<]+)</module>").matcher(Files.readString(Path.of("pom.xml")));
    List<String> modules = new ArrayList<>();
    while (matcher.find()) {
      modules.add(matcher.group(1));
    }
    return modules;
  }

  /** All the main source code, to look for names the documents mention. */
  private static String sources() throws IOException {
    StringBuilder all = new StringBuilder();
    for (String module : modules()) {
      Path main = Path.of(module, "src/main/java");
      try (Stream<Path> files = Files.walk(main)) {
        for (Path file : files.filter(path -> path.toString().endsWith(".java")).toList()) {
          all.append(Files.readString(file)).append('\n');
        }
      }
    }
    return all.toString();
  }
}
