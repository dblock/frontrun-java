package org.dblock.frontrun.junit;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.dblock.frontrun.Session;
import org.dblock.frontrun.TestRef;
import org.junit.platform.engine.TestExecutionResult;
import org.junit.platform.engine.support.descriptor.ClassSource;
import org.junit.platform.engine.support.descriptor.MethodSource;
import org.junit.platform.launcher.TestExecutionListener;
import org.junit.platform.launcher.TestIdentifier;
import org.junit.platform.launcher.TestPlan;

/** Records the lines each test ran, and credits a class's one-time setup to its tests. */
public final class FrontrunExecutionListener implements TestExecutionListener {
  private record Shared(Session.Group group, Set<TestRef> tests) {}

  private final Map<String, Session.Running> running = new ConcurrentHashMap<>();
  private final Map<String, Shared> shared = new ConcurrentHashMap<>();
  private volatile TestPlan plan;

  @Override
  public void testPlanExecutionStarted(TestPlan testPlan) {
    plan = testPlan;
    Session session = Frontrun.session();
    if (session.isSelecting()
        && !Frontrun.SEEN.isEmpty()
        && Frontrun.REPORTED.compareAndSet(false, true)) {
      session.report(Frontrun.SELECTED.size(), Frontrun.SEEN.size());
    }
  }

  @Override
  public void executionStarted(TestIdentifier identifier) {
    Session session = Frontrun.session();
    if (!session.isEnabled()) {
      return;
    }
    if (identifier.isContainer() && identifier.getSource().orElse(null) instanceof ClassSource) {
      shared.put(
          identifier.getUniqueId(),
          new Shared(session.beginGroup(), ConcurrentHashMap.newKeySet()));
    }
    if (identifier.isTest()) {
      TestRef ref = refOf(identifier);
      if (ref != null) {
        running.put(identifier.getUniqueId(), session.begin(ref));
        for (TestIdentifier ancestor : ancestors(identifier)) {
          Shared state = shared.get(ancestor.getUniqueId());
          if (state != null) {
            state.tests().add(ref);
          }
        }
      }
    }
  }

  @Override
  public void executionFinished(TestIdentifier identifier, TestExecutionResult result) {
    Session session = Frontrun.session();
    if (!session.isEnabled()) {
      return;
    }
    boolean failed = result.getStatus() == TestExecutionResult.Status.FAILED;
    Session.Running test = running.remove(identifier.getUniqueId());
    if (test != null) {
      test.finish(failed);
    } else if (failed) {
      session.markFailed();
    }
    Shared state = shared.remove(identifier.getUniqueId());
    if (state != null) {
      state.group().finish(state.tests());
    }
  }

  private TestRef refOf(TestIdentifier identifier) {
    if (identifier.getSource().orElse(null) instanceof MethodSource source) {
      return Frontrun.ref(source);
    }
    for (TestIdentifier ancestor : ancestors(identifier)) {
      if (ancestor.getSource().orElse(null) instanceof MethodSource source) {
        return Frontrun.ref(source);
      }
    }
    return null;
  }

  private List<TestIdentifier> ancestors(TestIdentifier identifier) {
    List<TestIdentifier> ancestors = new ArrayList<>();
    TestPlan current = plan;
    if (current == null) {
      return ancestors;
    }
    for (TestIdentifier parent = current.getParent(identifier).orElse(null);
        parent != null;
        parent = current.getParent(parent).orElse(null)) {
      ancestors.add(parent);
    }
    return ancestors;
  }
}
