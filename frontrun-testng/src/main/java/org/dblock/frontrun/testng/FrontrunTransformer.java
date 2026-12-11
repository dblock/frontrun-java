package org.dblock.frontrun.testng;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import org.dblock.frontrun.Session;
import org.dblock.frontrun.TestRef;
import org.testng.IAnnotationTransformer;
import org.testng.annotations.ITestAnnotation;

/**
 * Gives the likely tests a negative priority, so that they run first.
 *
 * <p>TestNG groups the methods an interceptor returns by class, so only the priority orders tests
 * across classes. A test of the last tier keeps priority 0, and a test with a priority of its own
 * keeps it.
 */
public final class FrontrunTransformer implements IAnnotationTransformer {
  @Override
  @SuppressWarnings("rawtypes")
  public void transform(
      ITestAnnotation annotation, Class testClass, Constructor testConstructor, Method testMethod) {
    Session session = Frontrun.session();
    if (!session.isEnabled() || testMethod == null || annotation.getPriority() != 0) {
      return;
    }
    TestRef ref = Frontrun.ref(testMethod.getDeclaringClass(), testMethod);
    annotation.setPriority(session.tier(ref) - 5);
  }
}
