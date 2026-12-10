package org.dblock.frontrun;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;

/** Gives each instrumented class an id and remembers where its lines come from. */
final class ClassRegistry {
  /** A class that was instrumented. */
  record Entry(String name, String sourceFile) {
    /** The source path relative to a source root, such as {@code org/example/Shop.java}. */
    String sourcePath() {
      int slash = name.lastIndexOf('/');
      String directory = slash < 0 ? "" : name.substring(0, slash + 1);
      return directory + (sourceFile == null ? name.substring(slash + 1) + ".java" : sourceFile);
    }
  }

  private static final Map<String, Integer> IDS = new HashMap<>();
  private static final Map<String, SortedSet<Integer>> EXECUTABLE = new TreeMap<>();
  private static final List<Entry> ENTRIES = new ArrayList<>();

  private ClassRegistry() {}

  /** Returns the id of a class, adding the class on first use. Names use slashes. */
  static synchronized int idOf(String name, String sourceFile) {
    Integer id = IDS.get(name);
    if (id != null) {
      return id;
    }
    ENTRIES.add(new Entry(name, sourceFile));
    IDS.put(name, ENTRIES.size() - 1);
    return ENTRIES.size() - 1;
  }

  /** Remembers that a line of a class holds code that can run. */
  static synchronized void addLine(int id, int line) {
    EXECUTABLE.computeIfAbsent(ENTRIES.get(id).sourcePath(), k -> new TreeSet<>()).add(line);
  }

  /** Returns the lines that can run in each instrumented source file. */
  static synchronized Map<String, SortedSet<Integer>> executableLines() {
    Map<String, SortedSet<Integer>> copy = new TreeMap<>();
    EXECUTABLE.forEach((path, lines) -> copy.put(path, new TreeSet<>(lines)));
    return copy;
  }

  /** Returns the class that has an id. */
  static synchronized Entry entry(int id) {
    return ENTRIES.get(id);
  }
}
