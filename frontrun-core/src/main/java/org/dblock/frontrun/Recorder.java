package org.dblock.frontrun;

import java.util.Map;
import java.util.Set;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Attributes line hits to tests.
 *
 * <p>A hit on the thread of a running test goes to that test. A hit on any other thread goes to
 * every running test, so that parallel runs, static initializers, and threads a test started never
 * under-attribute.
 */
public final class Recorder {
  /** The lines one test ran. */
  public static final class Scope implements AutoCloseable {
    private final Set<Long> hits = ConcurrentHashMap.newKeySet();
    private final Thread thread;

    private Scope(Thread thread) {
      this.thread = thread;
    }

    /** Ends the scope and returns the lines it ran, by source path. */
    public Map<String, SortedSet<Integer>> end() {
      close();
      Map<String, SortedSet<Integer>> lines = new TreeMap<>();
      for (long hit : hits) {
        ClassRegistry.Entry entry = ClassRegistry.entry((int) (hit >>> 32));
        lines.computeIfAbsent(entry.sourcePath(), k -> new TreeSet<>()).add((int) hit);
      }
      return lines;
    }

    @Override
    public void close() {
      RUNNING.remove(this);
      if (CURRENT.get() == this) {
        CURRENT.remove();
      }
    }
  }

  private static final Set<Scope> RUNNING = ConcurrentHashMap.newKeySet();
  private static final ThreadLocal<Scope> CURRENT = new ThreadLocal<>();

  private Recorder() {}

  /** Starts recording for the calling thread's test. */
  public static Scope begin() {
    Scope scope = new Scope(Thread.currentThread());
    CURRENT.set(scope);
    RUNNING.add(scope);
    return scope;
  }

  static void record(int classId, int line) {
    long hit = ((long) classId << 32) | (line & 0xffffffffL);
    Scope current = CURRENT.get();
    if (current != null) {
      current.hits.add(hit);
      return;
    }
    for (Scope scope : RUNNING) {
      scope.hits.add(hit);
    }
  }
}
