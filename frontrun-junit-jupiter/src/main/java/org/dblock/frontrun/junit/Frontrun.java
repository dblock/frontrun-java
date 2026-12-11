package org.dblock.frontrun.junit;

import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;
import org.dblock.frontrun.Session;
import org.dblock.frontrun.TestRef;
import org.junit.jupiter.api.Nested;
import org.junit.platform.commons.annotation.Testable;
import org.junit.platform.commons.support.AnnotationSupport;
import org.junit.platform.commons.support.HierarchyTraversalMode;
import org.junit.platform.engine.support.descriptor.MethodSource;

/** The session that the JUnit extension points share, and the names they give tests. */
final class Frontrun {
  /**
   * The tests discovery has seen, and the ones it kept. Runners that discover again per class see
   * tests twice.
   */
  static final Set<String> SEEN = ConcurrentHashMap.newKeySet();

  static final Set<String> SELECTED = ConcurrentHashMap.newKeySet();
  static final AtomicBoolean REPORTED = new AtomicBoolean();
  private static Session session;

  private Frontrun() {}

  /** Returns the session of the JVM, starting it on first use in the working directory. */
  static synchronized Session session() {
    if (session == null) {
      session = Session.start(Path.of("").toAbsolutePath());
    }
    return session;
  }

  /** Replaces the session, or clears it with null. For tests. */
  static synchronized void use(Session replacement) {
    session = replacement;
    SEEN.clear();
    SELECTED.clear();
    REPORTED.set(false);
  }

  /** Names a test method as the platform does: its class, its name, and its parameter types. */
  static TestRef ref(MethodSource source) {
    String parameters =
        source.getMethodParameterTypes() == null ? "" : source.getMethodParameterTypes();
    return new TestRef(
        key(source.getClassName(), source.getMethodName(), parameters), source.getClassName());
  }

  static TestRef ref(Class<?> testClass, Method method) {
    String parameters =
        Arrays.stream(method.getParameterTypes())
            .map(Class::getName)
            .collect(Collectors.joining(","));
    return new TestRef(key(testClass.getName(), method.getName(), parameters), testClass.getName());
  }

  private static String key(String className, String method, String parameters) {
    return className + "#" + method + "(" + parameters.replace(" ", "") + ")";
  }

  /** Returns the test methods of a class and of its nested classes. */
  static List<TestRef> testsOf(Class<?> testClass) {
    List<TestRef> tests = new ArrayList<>();
    for (Method method :
        AnnotationSupport.findAnnotatedMethods(
            testClass, Testable.class, HierarchyTraversalMode.TOP_DOWN)) {
      tests.add(ref(testClass, method));
    }
    for (Class<?> nested : testClass.getDeclaredClasses()) {
      if (isNested(nested)) {
        tests.addAll(testsOf(nested));
      }
    }
    return tests;
  }

  /** Returns whether the class is {@code @Nested}, which it is not when there is no Jupiter. */
  private static boolean isNested(Class<?> type) {
    try {
      return AnnotationSupport.isAnnotated(type, Nested.class);
    } catch (NoClassDefFoundError noJupiter) {
      return false;
    }
  }
}
