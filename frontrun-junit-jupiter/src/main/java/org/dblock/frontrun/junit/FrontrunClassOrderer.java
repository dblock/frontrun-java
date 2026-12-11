package org.dblock.frontrun.junit;

import java.util.IdentityHashMap;
import java.util.Map;
import org.dblock.frontrun.Session;
import org.junit.jupiter.api.ClassDescriptor;
import org.junit.jupiter.api.ClassOrderer;
import org.junit.jupiter.api.ClassOrdererContext;

/** Orders test classes by their best test: the classes most likely to fail run first. */
public final class FrontrunClassOrderer implements ClassOrderer {
  @Override
  public void orderClasses(ClassOrdererContext context) {
    Session session = Frontrun.session();
    if (!session.isEnabled()) {
      return;
    }
    Map<ClassDescriptor, Long> ranks = new IdentityHashMap<>();
    for (ClassDescriptor descriptor : context.getClassDescriptors()) {
      ranks.put(descriptor, session.rank(Frontrun.testsOf(descriptor.getTestClass())));
    }
    context.getClassDescriptors().sort((a, b) -> Long.compare(ranks.get(a), ranks.get(b)));
  }
}
