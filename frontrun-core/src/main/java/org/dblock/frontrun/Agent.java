package org.dblock.frontrun;

import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.Instrumentation;
import java.nio.file.Path;
import java.security.ProtectionDomain;
import net.bytebuddy.agent.ByteBuddyAgent;

/** Instruments the project's own classes, loaded or not yet loaded, in the running JVM. */
public final class Agent {
  private static boolean installed;

  private Agent() {}

  /** Instruments classes loaded from folders under {@code root}. Safe to call more than once. */
  public static synchronized void install(Path root) {
    if (installed) {
      return;
    }
    Instrumentation instrumentation = ByteBuddyAgent.install();
    Path base = root.toAbsolutePath().normalize();
    instrumentation.addTransformer(new Transformer(base), true);
    for (Class<?> loaded : instrumentation.getAllLoadedClasses()) {
      if (instrumentation.isModifiableClass(loaded)
          && !loaded.getName().startsWith("org.dblock.frontrun.")
          && Transformer.isProject(loaded, base)) {
        try {
          instrumentation.retransformClasses(loaded);
        } catch (Exception | LinkageError cannotRetransform) {
          // The class stays uninstrumented, which only makes its tests run later than needed.
        }
      }
    }
    installed = true;
  }

  record Transformer(Path root) implements ClassFileTransformer {
    @Override
    public byte[] transform(
        ClassLoader loader,
        String name,
        Class<?> redefined,
        ProtectionDomain domain,
        byte[] bytes) {
      if (name == null || name.startsWith("org/dblock/frontrun/") || !isProject(domain, root)) {
        return null;
      }
      try {
        return Instrumenter.instrument(bytes);
      } catch (RuntimeException cannotInstrument) {
        return null;
      }
    }

    static boolean isProject(Class<?> type, Path root) {
      return isProject(type.getProtectionDomain(), root);
    }

    static boolean isProject(ProtectionDomain domain, Path root) {
      if (domain == null || domain.getCodeSource() == null) {
        return false;
      }
      try {
        Path location = Path.of(domain.getCodeSource().getLocation().toURI()).normalize();
        return location.startsWith(root) && java.nio.file.Files.isDirectory(location);
      } catch (Exception notAFolder) {
        return false;
      }
    }
  }
}
