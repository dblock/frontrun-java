package org.dblock.frontrun;

import java.util.ArrayList;
import java.util.List;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Handle;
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
      return new Probing(next);
    }

    /**
     * Adds a probe for each line number, in front of the first instruction of the line.
     *
     * <p>ASM reports a line number before the stack map frame of the same offset, and a frame has
     * to describe the first instruction at its offset, which a loop head or another branch target
     * jumps to. So the probe waits until the frame has been written, then goes in front of the next
     * instruction.
     */
    private final class Probing extends MethodVisitor {
      private final List<Integer> pending = new ArrayList<>();

      Probing(MethodVisitor next) {
        super(Opcodes.ASM9, next);
      }

      @Override
      public void visitLineNumber(int line, Label start) {
        super.visitLineNumber(line, start);
        if (id < 0) {
          id = ClassRegistry.idOf(name, sourceFile);
        }
        lines = true;
        ClassRegistry.addLine(id, line);
        pending.add(line);
      }

      @Override
      public void visitFrame(int type, int numLocal, Object[] local, int numStack, Object[] stack) {
        super.visitFrame(type, numLocal, local, numStack, stack);
        probe();
      }

      private void probe() {
        for (int line : pending) {
          super.visitLdcInsn(id);
          super.visitLdcInsn(line);
          super.visitMethodInsn(Opcodes.INVOKESTATIC, PROBES, "hit", "(II)V", false);
        }
        pending.clear();
      }

      @Override
      public void visitInsn(int opcode) {
        probe();
        super.visitInsn(opcode);
      }

      @Override
      public void visitIntInsn(int opcode, int operand) {
        probe();
        super.visitIntInsn(opcode, operand);
      }

      @Override
      public void visitVarInsn(int opcode, int varIndex) {
        probe();
        super.visitVarInsn(opcode, varIndex);
      }

      @Override
      public void visitTypeInsn(int opcode, String type) {
        probe();
        super.visitTypeInsn(opcode, type);
      }

      @Override
      public void visitFieldInsn(int opcode, String owner, String name, String descriptor) {
        probe();
        super.visitFieldInsn(opcode, owner, name, descriptor);
      }

      @Override
      public void visitMethodInsn(
          int opcode, String owner, String name, String descriptor, boolean isInterface) {
        probe();
        super.visitMethodInsn(opcode, owner, name, descriptor, isInterface);
      }

      @Override
      public void visitInvokeDynamicInsn(
          String name, String descriptor, Handle handle, Object... arguments) {
        probe();
        super.visitInvokeDynamicInsn(name, descriptor, handle, arguments);
      }

      @Override
      public void visitJumpInsn(int opcode, Label label) {
        probe();
        super.visitJumpInsn(opcode, label);
      }

      @Override
      public void visitLdcInsn(Object value) {
        probe();
        super.visitLdcInsn(value);
      }

      @Override
      public void visitIincInsn(int varIndex, int increment) {
        probe();
        super.visitIincInsn(varIndex, increment);
      }

      @Override
      public void visitTableSwitchInsn(int min, int max, Label dflt, Label... labels) {
        probe();
        super.visitTableSwitchInsn(min, max, dflt, labels);
      }

      @Override
      public void visitLookupSwitchInsn(Label dflt, int[] keys, Label[] labels) {
        probe();
        super.visitLookupSwitchInsn(dflt, keys, labels);
      }

      @Override
      public void visitMultiANewArrayInsn(String descriptor, int numDimensions) {
        probe();
        super.visitMultiANewArrayInsn(descriptor, numDimensions);
      }
    }
  }
}
