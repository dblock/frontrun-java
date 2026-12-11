package org.dblock.frontrun.testng;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.dblock.frontrun.Session;
import org.dblock.frontrun.TestRef;
import org.testng.IClassListener;
import org.testng.IConfigurationListener;
import org.testng.IExecutionListener;
import org.testng.IMethodInstance;
import org.testng.IMethodInterceptor;
import org.testng.ISuite;
import org.testng.ISuiteListener;
import org.testng.ITestClass;
import org.testng.ITestContext;
import org.testng.ITestListener;
import org.testng.ITestNGMethod;
import org.testng.ITestResult;
import org.testng.xml.XmlTest;

/**
 * Orders and selects TestNG test methods, and records the lines each one runs.
 *
 * <p>TestNG loads it through {@code META-INF/services}, so adding the dependency is the whole
 * setup.
 */
public final class FrontrunListener
    implements IMethodInterceptor,
        ITestListener,
        IClassListener,
        IConfigurationListener,
        ISuiteListener,
        IExecutionListener {
  private record Shared(Session.Group group, Set<TestRef> tests) {}

  private static final Shared NONE = new Shared(tests -> {}, ConcurrentHashMap.newKeySet());

  private final Map<ITestResult, Session.Running> running =
      Collections.synchronizedMap(new IdentityHashMap<>());
  private final Map<ITestContext, Shared> shared =
      Collections.synchronizedMap(new IdentityHashMap<>());
  private final Map<ITestClass, Shared> classes =
      Collections.synchronizedMap(new IdentityHashMap<>());
  private volatile boolean filtered;

  /**
   * Lets methods of different classes run in rank order. TestNG runs the classes of a {@code
   * <test>} in the order listed, unless {@code preserve-order} is false.
   */
  @Override
  public void onStart(ISuite suite) {
    if (Frontrun.session().isEnabled()) {
      for (XmlTest test : suite.getXmlSuite().getTests()) {
        test.setPreserveOrder(false);
      }
    }
  }

  @Override
  public List<IMethodInstance> intercept(List<IMethodInstance> methods, ITestContext context) {
    Session session = Frontrun.session();
    if (!session.isEnabled()) {
      return methods;
    }
    report(session, context);
    List<IMethodInstance> kept = new ArrayList<>();
    Map<IMethodInstance, Long> ranks = new IdentityHashMap<>();
    for (IMethodInstance instance : methods) {
      TestRef ref = Frontrun.ref(instance.getMethod());
      if (session.isSelected(ref)) {
        kept.add(instance);
        ranks.put(instance, session.rank(ref));
      }
    }
    // A priority, the project's or the one the transformer gave a likely test, comes first.
    kept.sort(
        Comparator.<IMethodInstance>comparingInt(instance -> instance.getMethod().getPriority())
            .thenComparingLong(ranks::get));
    return kept;
  }

  /**
   * Says once what {@code FRONTRUN_ONLY} selected, counting the test methods of the whole suite.
   */
  private static void report(Session session, ITestContext context) {
    if (!session.isSelecting() || !Frontrun.REPORTED.compareAndSet(false, true)) {
      return;
    }
    Set<String> all = new HashSet<>();
    Set<String> selected = new HashSet<>();
    for (ITestNGMethod method : context.getSuite().getAllMethods()) {
      if (method.isTest()) {
        TestRef ref = Frontrun.ref(method);
        all.add(ref.key());
        if (session.isSelected(ref)) {
          selected.add(ref.key());
        }
      }
    }
    session.report(selected.size(), all.size());
  }

  @Override
  public void onStart(ITestContext context) {
    Session session = Frontrun.session();
    if (!session.isEnabled()) {
      return;
    }
    if (context.getIncludedGroups().length > 0 || context.getExcludedGroups().length > 0) {
      filtered = true;
    }
    shared.put(context, new Shared(session.beginGroup(), ConcurrentHashMap.newKeySet()));
  }

  @Override
  public void onBeforeClass(ITestClass testClass) {
    Session session = Frontrun.session();
    if (session.isEnabled()) {
      classes.put(testClass, new Shared(session.beginGroup(), ConcurrentHashMap.newKeySet()));
    }
  }

  @Override
  public void onAfterClass(ITestClass testClass) {
    Shared state = classes.remove(testClass);
    if (state != null) {
      state.group().finish(state.tests());
    }
  }

  @Override
  public void onFinish(ITestContext context) {
    Shared state = shared.remove(context);
    if (state != null) {
      state.group().finish(state.tests());
    }
  }

  @Override
  public void onTestStart(ITestResult result) {
    Session session = Frontrun.session();
    if (!session.isEnabled()) {
      return;
    }
    TestRef ref = Frontrun.ref(result.getMethod());
    running.put(result, session.begin(ref));
    for (Shared state :
        List.of(
            shared.getOrDefault(result.getTestContext(), NONE),
            classes.getOrDefault(result.getTestClass(), NONE))) {
      state.tests().add(ref);
    }
  }

  @Override
  public void onTestSuccess(ITestResult result) {
    finish(result, false);
  }

  @Override
  public void onTestFailure(ITestResult result) {
    finish(result, true);
  }

  @Override
  public void onTestFailedButWithinSuccessPercentage(ITestResult result) {
    finish(result, false);
  }

  @Override
  public void onTestSkipped(ITestResult result) {
    finish(result, false);
  }

  private void finish(ITestResult result, boolean failed) {
    Session.Running test = running.remove(result);
    if (test != null) {
      test.finish(failed);
    } else if (failed) {
      Frontrun.session().markFailed();
    }
  }

  @Override
  public void onConfigurationFailure(ITestResult result) {
    Frontrun.session().markFailed();
  }

  @Override
  public void onExecutionFinish() {
    Session session = Frontrun.session();
    if (!session.isEnabled()) {
      return;
    }
    boolean complete = !session.isSelecting() && !filtered && System.getProperty("test") == null;
    session.finish(complete);
  }
}
