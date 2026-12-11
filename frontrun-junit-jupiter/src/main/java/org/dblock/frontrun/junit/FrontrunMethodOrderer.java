package org.dblock.frontrun.junit;

import java.util.IdentityHashMap;
import java.util.Map;
import org.dblock.frontrun.Session;
import org.junit.jupiter.api.MethodDescriptor;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.MethodOrdererContext;

/** Orders the test methods of a class: the ones most likely to fail run first. */
public final class FrontrunMethodOrderer implements MethodOrderer {
  @Override
  public void orderMethods(MethodOrdererContext context) {
    Session session = Frontrun.session();
    if (!session.isEnabled()) {
      return;
    }
    Map<MethodDescriptor, Long> ranks = new IdentityHashMap<>();
    for (MethodDescriptor descriptor : context.getMethodDescriptors()) {
      ranks.put(
          descriptor, session.rank(Frontrun.ref(context.getTestClass(), descriptor.getMethod())));
    }
    context.getMethodDescriptors().sort((a, b) -> Long.compare(ranks.get(a), ranks.get(b)));
  }
}
