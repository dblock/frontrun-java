package org.dblock.frontrun;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Finds what changed since the baseline commit, including staged, unstaged, and untracked files.
 *
 * <p>The rules are conservative, so that selecting tests never skips one that could fail.
 */
public final class Changes {
  /** Paths to ignore and paths that always mean a full run, as globs relative to the project. */
  public record Rules(List<String> ignore, List<String> fullRun) {
    static final List<String> IGNORED = List.of("**/*.md", ".github/**");

    static final List<String> FULL_RUN =
        List.of(
            "**/pom.xml",
            "**/build.gradle",
            "**/build.gradle.kts",
            "**/settings.gradle",
            "**/settings.gradle.kts",
            "**/gradle.properties",
            "gradle/**",
            ".mvn/**",
            "**/module-info.java",
            "**/src/*/resources/**",
            "**/META-INF/services/**");

    /** The built-in rules plus additional paths from configuration. */
    public static Rules with(List<String> ignore, List<String> fullRun) {
      List<String> ignored = new ArrayList<>(IGNORED);
      ignored.addAll(ignore);
      List<String> full = new ArrayList<>(FULL_RUN);
      full.addAll(fullRun);
      return new Rules(List.copyOf(ignored), List.copyOf(full));
    }

    /** The built-in rules. */
    public static Rules defaults() {
      return with(List.of(), List.of());
    }
  }

  /**
   * What changed.
   *
   * @param fullReason why every test is likely, or null when the changes map to lines
   * @param changedTests the changed or new test files, relative to the project
   * @param lines the changed lines of each file, in the baseline's line numbers
   */
  public record Result(
      String fullReason, Set<String> changedTests, Map<String, SortedSet<Integer>> lines) {
    /** Whether every test is likely. */
    public boolean isFull() {
      return fullReason != null;
    }
  }

  private enum Kind {
    ADDED,
    DELETED,
    MODIFIED
  }

  private record Entry(Kind kind, String path) {}

  private record Hunk(int oldStart, int oldCount, int newStart, int newCount) {}

  private static final Pattern HUNK =
      Pattern.compile("^@@ -(\\d+)(?:,(\\d+))? \\+(\\d+)(?:,(\\d+))? @@");
  private static final Pattern TEST_PATH = Pattern.compile("(^|/)src/test/");

  /** How many git commands run at once. */
  private static final int GIT_PROCESSES = 8;

  private Changes() {}

  /** Compares the working tree of a project with a baseline commit. */
  public static Result analyze(Path root, String baseline, Rules rules) throws IOException {
    ExecutorService git =
        Executors.newFixedThreadPool(
            GIT_PROCESSES,
            task -> {
              Thread thread = new Thread(task, "frontrun-git");
              thread.setDaemon(true);
              return thread;
            });
    try {
      return analyze(git, root, baseline, rules);
    } finally {
      git.shutdownNow();
    }
  }

  private static Result analyze(ExecutorService git, Path root, String baseline, Rules rules)
      throws IOException {
    // The three commands that read the changes do not depend on each other.
    CompletableFuture<String> names =
        Git.start(git, root, "diff", "--name-status", "-z", "--no-renames", baseline);
    CompletableFuture<String> patch =
        Git.start(
            git, root, "diff", "--no-ext-diff", "--no-renames", "--no-color", "-U0", baseline);
    CompletableFuture<String> untracked =
        Git.start(git, root, "ls-files", "--others", "--exclude-standard", "-z");
    List<Entry> entries = new ArrayList<>();
    String[] status = Git.await(names).split("\0");
    for (int i = 0; i + 1 < status.length; i += 2) {
      entries.add(new Entry(kindOf(status[i]), status[i + 1]));
    }
    List<List<Hunk>> hunks = hunks(Git.await(patch));
    if (hunks.size() != entries.size()) {
      return full("The diff could not be read.");
    }
    List<Hunk> none = List.of();
    List<List<Hunk>> all = new ArrayList<>(hunks);
    for (String path : Git.await(untracked).split("\0")) {
      if (!path.isEmpty()) {
        entries.add(new Entry(Kind.ADDED, path));
        all.add(none);
      }
    }

    // The old content of every file that the loop below reads comes from its own process.
    Map<String, CompletableFuture<String>> olds = new HashMap<>();
    for (Entry entry : entries) {
      String path = entry.path();
      if (entry.kind() != Kind.ADDED
          && (path.endsWith(".java") || path.endsWith(".kt"))
          && !matchesAny(rules.ignore(), path)
          && !matchesAny(rules.fullRun(), path)) {
        olds.put(path, Git.start(git, root, "show", baseline + ":" + path));
      }
    }

    Set<String> changedTests = new LinkedHashSet<>();
    Map<String, SortedSet<Integer>> lines = new TreeMap<>();
    for (int i = 0; i < entries.size(); i++) {
      Entry entry = entries.get(i);
      String path = entry.path();
      if (matchesAny(rules.ignore(), path)) {
        continue;
      }
      if (matchesAny(rules.fullRun(), path)) {
        return full(path + " always means a full run.");
      }
      if (!path.endsWith(".java") && !path.endsWith(".kt")) {
        return full(path + " is not a Java or Kotlin file.");
      }
      boolean test = TEST_PATH.matcher(path).find();
      boolean nested = path.endsWith(".kt");
      switch (entry.kind()) {
        case ADDED -> {
          if (!test) {
            return full(path + " is a new source file.");
          }
          changedTests.add(path);
        }
        case DELETED -> addCodeLines(lines, path, Git.await(olds.get(path)), nested);
        case MODIFIED -> {
          String old = Git.await(olds.get(path));
          String current =
              new String(Files.readAllBytes(root.resolve(path)), StandardCharsets.UTF_8);
          if (modified(lines, path, old, current, all.get(i), nested) && test) {
            changedTests.add(path);
          }
        }
      }
    }
    return new Result(null, changedTests, lines);
  }

  private static Result full(String reason) {
    return new Result(reason, Set.of(), Map.of());
  }

  private static Kind kindOf(String status) {
    return switch (status.charAt(0)) {
      case 'A' -> Kind.ADDED;
      case 'D' -> Kind.DELETED;
      default -> Kind.MODIFIED;
    };
  }

  private static boolean matchesAny(List<String> globs, String path) {
    for (String glob : globs) {
      if (Globs.matches(glob, path)) {
        return true;
      }
    }
    return false;
  }

  private static List<List<Hunk>> hunks(String diff) {
    List<List<Hunk>> files = new ArrayList<>();
    for (String line : diff.split("\n")) {
      if (line.startsWith("diff --git ")) {
        files.add(new ArrayList<>());
      } else if (line.startsWith("@@ ")) {
        Matcher m = HUNK.matcher(line);
        if (m.find() && !files.isEmpty()) {
          files
              .get(files.size() - 1)
              .add(
                  new Hunk(
                      Integer.parseInt(m.group(1)), count(m.group(2)),
                      Integer.parseInt(m.group(3)), count(m.group(4))));
        }
      }
    }
    return files;
  }

  private static int count(String group) {
    return group == null ? 1 : Integer.parseInt(group);
  }

  private static void addCodeLines(
      Map<String, SortedSet<Integer>> lines, String path, String old, boolean nested) {
    BitSet code = Comments.codeLines(old, nested);
    for (int line = code.nextSetBit(0); line >= 0; line = code.nextSetBit(line + 1)) {
      lines.computeIfAbsent(path, k -> new TreeSet<>()).add(line);
    }
  }

  /** Adds the changed lines of a modified file and returns whether any hunk changed code. */
  private static boolean modified(
      Map<String, SortedSet<Integer>> lines,
      String path,
      String old,
      String current,
      List<Hunk> hunks,
      boolean nested) {
    BitSet oldCode = Comments.codeLines(old, nested);
    BitSet newCode = Comments.codeLines(current, nested);
    int oldTotal = Comments.lineCount(old);
    boolean changed = false;
    for (Hunk hunk : hunks) {
      int oldEnd = hunk.oldStart() + hunk.oldCount();
      int newEnd = hunk.newStart() + hunk.newCount();
      boolean oldHasCode =
          hunk.oldCount() > 0
              && oldCode.nextSetBit(hunk.oldStart()) >= 0
              && oldCode.nextSetBit(hunk.oldStart()) < oldEnd;
      boolean newHasCode =
          hunk.newCount() > 0
              && newCode.nextSetBit(hunk.newStart()) >= 0
              && newCode.nextSetBit(hunk.newStart()) < newEnd;
      if (!oldHasCode && !newHasCode) {
        continue;
      }
      changed = true;
      SortedSet<Integer> set = lines.computeIfAbsent(path, k -> new TreeSet<>());
      if (oldHasCode) {
        for (int l = oldCode.nextSetBit(hunk.oldStart());
            l >= 0 && l < oldEnd;
            l = oldCode.nextSetBit(l + 1)) {
          set.add(l);
        }
      }
      if (!oldHasCode || hunk.oldCount() == 0) {
        // Code appeared where the baseline had none, so it maps to the lines on both sides.
        int before = hunk.oldCount() == 0 ? hunk.oldStart() : hunk.oldStart() - 1;
        int after = hunk.oldCount() == 0 ? hunk.oldStart() + 1 : oldEnd;
        if (before >= 1 && before <= oldTotal) {
          set.add(before);
        }
        if (after >= 1 && after <= oldTotal) {
          set.add(after);
        }
      }
    }
    return changed;
  }
}
