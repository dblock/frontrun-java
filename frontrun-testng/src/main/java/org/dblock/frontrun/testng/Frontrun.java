package org.dblock.frontrun.testng;

import java.nio.file.Path;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;
import org.dblock.frontrun.Session;
import org.dblock.frontrun.TestRef;
import org.testng.ITestNGMethod;

/** The session that the TestNG listener shares, and the names it gives tests. */
final class Frontrun {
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
    REPORTED.set(false);
  }

  /** Names a test method of a class. */
  static TestRef ref(Class<?> testClass, java.lang.reflect.Method method) {
    String parameters =
        Arrays.stream(method.getParameterTypes())
            .map(Class::getName)
            .collect(Collectors.joining(","));
    return new TestRef(
        testClass.getName() + "#" + method.getName() + "(" + parameters + ")", testClass.getName());
  }

  /** Names a test method by its runtime class, its name, and its parameter types. */
  static TestRef ref(ITestNGMethod method) {
    String parameters =
        Arrays.stream(method.getConstructorOrMethod().getParameterTypes())
            .map(Class::getName)
            .collect(Collectors.joining(","));
    String className = method.getRealClass().getName();
    return new TestRef(
        className + "#" + method.getMethodName() + "(" + parameters + ")", className);
  }
}
