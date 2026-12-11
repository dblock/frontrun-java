package org.dblock.frontrun;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * A deterministic project of a given size, for the benchmarks.
 *
 * <p>A project with {@code n} tests has {@code n / 5} source files of 100 lines each, with code on
 * every even line. Each test runs 20 lines of each of 5 files, picked by a generator with a fixed
 * seed, so every run of a benchmark sees the same project. A change touches 2 lines of each of 3
 * files.
 */
final class Workload {
  static final long SEED = 42;
  static final int LINES = 100;
  static final int FILES_PER_TEST = 5;
  static final int LINES_PER_FILE = 20;
  static final int CHANGED_FILES = 3;

  final int tests;
  final int files;

  /** For each test, the files and lines it runs, as {@code file * 1000 + line}. */
  final int[][] hits;

  Workload(int tests) {
    this.tests = tests;
    this.files = Math.max(FILES_PER_TEST, tests / 5);
    Random random = new Random(SEED);
    this.hits = new int[tests][];
    for (int test = 0; test < tests; test++) {
      SortedSet<Integer> chosen = new TreeSet<>();
      while (chosen.size() < FILES_PER_TEST) {
        chosen.add(random.nextInt(files));
      }
      List<Integer> packed = new ArrayList<>();
      for (int file : chosen) {
        SortedSet<Integer> lines = new TreeSet<>();
        while (lines.size() < LINES_PER_FILE) {
          lines.add(2 * (1 + random.nextInt(LINES / 2)));
        }
        for (int line : lines) {
          packed.add(file * 1000 + line);
        }
      }
      hits[test] = packed.stream().mapToInt(Integer::intValue).toArray();
    }
  }

  /** The path of a source file as the coverage map names it. */
  static String key(int file) {
    return "shop/p" + (file % 20) + "/C" + file + ".java";
  }

  static String projectPath(int file) {
    return "src/main/java/" + key(file);
  }

  List<TestRef> refs() {
    List<TestRef> refs = new ArrayList<>();
    for (int test = 0; test < tests; test++) {
      String className = "shop.T" + test / 10;
      refs.add(new TestRef(className + "#test" + test + "()", className));
    }
    return refs;
  }

  /** The coverage map a full run of these tests would record. */
  CoverageMap map() {
    Map<String, SortedSet<Integer>> executable = new TreeMap<>();
    for (int file = 0; file < files; file++) {
      SortedSet<Integer> lines = new TreeSet<>();
      for (int line = 2; line <= LINES; line += 2) {
        lines.add(line);
      }
      executable.put(key(file), lines);
    }
    Map<String, Map<String, SortedSet<Integer>>> map = new LinkedHashMap<>();
    List<TestRef> refs = refs();
    for (int test = 0; test < tests; test++) {
      Map<String, SortedSet<Integer>> covered = new TreeMap<>();
      for (int packed : hits[test]) {
        covered.computeIfAbsent(key(packed / 1000), k -> new TreeSet<>()).add(packed % 1000);
      }
      map.put(refs.get(test).key(), covered);
    }
    return new CoverageMap(map, executable);
  }

  /** The changes of a working tree that edits two lines of each of three files. */
  Changes.Result changes() {
    Random random = new Random(SEED + 1);
    Map<String, SortedSet<Integer>> lines = new TreeMap<>();
    while (lines.size() < CHANGED_FILES) {
      lines.put(projectPath(random.nextInt(files)), new TreeSet<>(Set.of(10, 50)));
    }
    return new Changes.Result(null, Set.of(), lines);
  }

  /** A history where every fiftieth test failed in the last run. */
  History history() {
    Map<String, History.Entry> entries = new HashMap<>();
    List<TestRef> refs = refs();
    for (int test = 0; test < tests; test++) {
      entries.put(refs.get(test).key(), new History.Entry(List.of(test % 50 == 0), 10 + test % 90));
    }
    return new History(entries);
  }

  /** Registers the files as instrumented classes, and returns the id of each. */
  int[] ids() {
    int[] ids = new int[files];
    for (int file = 0; file < files; file++) {
      String key = key(file);
      ids[file] =
          ClassRegistry.idOf(
              key.substring(0, key.length() - ".java".length()), "C" + file + ".java");
      for (int line = 2; line <= LINES; line += 2) {
        ClassRegistry.addLine(ids[file], line);
      }
    }
    return ids;
  }

  /** Creates a Git repository holding the source files, committed, with a clean working tree. */
  Path repository() throws IOException, InterruptedException {
    Path root = Files.createTempDirectory("frontrun-benchmark");
    Files.writeString(root.resolve("pom.xml"), "<project/>\n");
    Files.writeString(root.resolve(".gitignore"), "target/\n");
    for (int file = 0; file < files; file++) {
      Path path = root.resolve(projectPath(file));
      Files.createDirectories(path.getParent());
      Files.writeString(path, source(file, false));
    }
    git(root, "init", "-q", "-b", "master");
    git(root, "config", "user.email", "benchmark@example.com");
    git(root, "config", "user.name", "Benchmark");
    git(root, "config", "commit.gpgsign", "false");
    git(root, "add", "-A");
    git(root, "commit", "-q", "-m", "Baseline.");
    return root;
  }

  /** Edits two lines of each changed file in the working tree. */
  void change(Path root) throws IOException {
    for (String path : changes().lines().keySet()) {
      int file = Integer.parseInt(path.replaceAll(".*/C(\\d+)\\.java", "$1"));
      Files.writeString(root.resolve(path), source(file, true));
    }
  }

  private static String source(int file, boolean changed) {
    StringBuilder text = new StringBuilder();
    text.append("package shop.p").append(file % 20).append(";\n");
    text.append("public class C").append(file).append(" {\n");
    for (int line = 3; line <= LINES - 1; line++) {
      if (line % 2 == 0) {
        boolean edit = changed && (line == 10 || line == 50);
        text.append("  int m")
            .append(line)
            .append("() { return ")
            .append(edit ? -line : line)
            .append("; }\n");
      } else {
        text.append("  // Line ").append(line).append(".\n");
      }
    }
    text.append("}\n");
    return text.toString();
  }

  static void git(Path root, String... arguments) throws IOException, InterruptedException {
    List<String> command = new ArrayList<>(List.of("git"));
    command.addAll(List.of(arguments));
    Process process =
        new ProcessBuilder(command).directory(root.toFile()).redirectErrorStream(true).start();
    String output = new String(process.getInputStream().readAllBytes());
    if (process.waitFor() != 0) {
      throw new IOException(String.join(" ", command) + " failed: " + output);
    }
  }
}
