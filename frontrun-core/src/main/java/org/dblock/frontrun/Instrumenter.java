package org.dblock.frontrun;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/** Rewrites a class so that each source line calls {@link Probes#hit(int, int)}. */
final class Instrumenter {
  private static final String PROBES = "org/dblock/frontrun/Probes";

  private Instrumenter() {}

  /** Returns the rewritten class, or null when the class has no lines or cannot be read. */
  static byte[] instrument(byte[] bytes) {
    ClassReader reader;
    try {
      reader = new ClassReader(bytes);
    } catch (IllegalArgumentException unsupportedVersion) {
      return null;
    }
    ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
    Visitor visitor = new Visitor(writer);
    reader.accept(visitor, 0);
    return visitor.lines ? writer.toByteArray() : null;
  }

  private static final class Visitor extends ClassVisitor {
    private String name;
    private String sourceFile;
    private int id = -1;
    boolean lines;

    Visitor(ClassVisitor next) {
      super(Opcodes.ASM9, next);
    }

    @Override
    public void visit(
        int version,
        int access,
        String name,
        String signature,
        String superName,
        String[] interfaces) {
      this.name = name;
      super.visit(version, access, name, signature, superName, interfaces);
    }

    @Override
    public void visitSource(String source, String debug) {
      this.sourceFile = source;
      super.visitSource(source, debug);
    }

    @Override
    public MethodVisitor visitMethod(
        int access, String methodName, String descriptor, String signature, String[] exceptions) {
      MethodVisitor next = super.visitMethod(access, methodName, descriptor, signature, exceptions);
      return new MethodVisitor(Opcodes.ASM9, next) {
        @Override
        public void visitLineNumber(int line, Label start) {
          super.visitLineNumber(line, start);
          if (id < 0) {
            id = ClassRegistry.idOf(name, sourceFile);
          }
          lines = true;
          ClassRegistry.addLine(id, line);
          visitLdcInsn(id);
          visitLdcInsn(line);
          visitMethodInsn(Opcodes.INVOKESTATIC, PROBES, "hit", "(II)V", false);
        }
      };
    }
  }
}
