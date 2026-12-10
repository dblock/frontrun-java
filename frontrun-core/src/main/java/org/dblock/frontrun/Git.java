package org.dblock.frontrun;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Runs the {@code git} command in a project folder. */
final class Git {
  private Git() {}

  /** Returns what a git command prints to standard output, and fails when it exits non-zero. */
  static String run(Path root, String... arguments) throws IOException {
    List<String> command = new ArrayList<>();
    command.add("git");
    command.add("-c");
    command.add("core.quotepath=off");
    command.addAll(List.of(arguments));
    Path errors = Files.createTempFile("frontrun-git", ".err");
    try {
      Process process =
          new ProcessBuilder(command)
              .directory(root.toFile())
              .redirectError(errors.toFile())
              .start();
      byte[] output = process.getInputStream().readAllBytes();
      int exit = process.waitFor();
      if (exit != 0) {
        String message = Files.readString(errors, StandardCharsets.UTF_8).strip();
        throw new IOException("git " + String.join(" ", arguments) + " failed: " + message);
      }
      return new String(output, StandardCharsets.UTF_8);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IOException("Interrupted while running git.", e);
    } finally {
      Files.deleteIfExists(errors);
    }
  }
}
