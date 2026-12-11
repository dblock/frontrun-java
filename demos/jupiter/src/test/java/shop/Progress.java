package shop;

import org.junit.platform.engine.TestExecutionResult;
import org.junit.platform.engine.support.descriptor.MethodSource;
import org.junit.platform.launcher.TestExecutionListener;
import org.junit.platform.launcher.TestIdentifier;

/** Prints each test as it finishes, so the order is easy to follow in the demo. */
public class Progress implements TestExecutionListener {
  @Override
  public void executionFinished(TestIdentifier test, TestExecutionResult result) {
    if (test.isTest() && test.getSource().orElse(null) instanceof MethodSource source) {
      String status = result.getStatus() == TestExecutionResult.Status.SUCCESSFUL ? "passed" : "failed";
      System.out.println(status + " " + source.getClassName() + "." + source.getMethodName());
    }
  }
}
