package shop;

import org.testng.IInvokedMethod;
import org.testng.IInvokedMethodListener;
import org.testng.ITestResult;

/** Prints each test as it finishes, so the order is easy to follow in the demo. */
public class Progress implements IInvokedMethodListener {
  @Override
  public void afterInvocation(IInvokedMethod method, ITestResult result) {
    // Surefire finds the tests with a dry run first, which reports every test as passed.
    if (method.isTestMethod() && !Boolean.getBoolean("testng.mode.dryrun")) {
      String status = result.isSuccess() ? "passed" : "failed";
      System.out.println(status + " " + result.getTestClass().getName() + "." + result.getMethod().getMethodName());
    }
  }
}
