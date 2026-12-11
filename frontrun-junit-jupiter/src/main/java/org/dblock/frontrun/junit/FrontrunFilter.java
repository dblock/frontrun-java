package org.dblock.frontrun.junit;

import org.dblock.frontrun.Session;
import org.dblock.frontrun.TestRef;
import org.junit.platform.engine.FilterResult;
import org.junit.platform.engine.TestDescriptor;
import org.junit.platform.engine.support.descriptor.MethodSource;
import org.junit.platform.launcher.PostDiscoveryFilter;

/** Leaves out the tests that {@code FRONTRUN_ONLY} does not select. */
public final class FrontrunFilter implements PostDiscoveryFilter {
  @Override
  public FilterResult apply(TestDescriptor descriptor) {
    Session session = Frontrun.session();
    if (!session.isEnabled()
        || !(descriptor.getSource().orElse(null) instanceof MethodSource source)) {
      return FilterResult.included("Frontrun only filters test methods.");
    }
    TestRef ref = Frontrun.ref(source);
    Frontrun.SEEN.add(ref.key());
    if (session.isSelected(ref)) {
      Frontrun.SELECTED.add(ref.key());
      return FilterResult.included("Frontrun selected the test.");
    }
    return FilterResult.excluded("Frontrun: the test is not likely to fail.");
  }
}
