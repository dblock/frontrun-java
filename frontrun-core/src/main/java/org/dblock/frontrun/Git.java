package org.dblock.frontrun;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;

/** Runs the {@code git} command in a project folder, alone or several at once. */
final class Git {
  private Git() {}

  /** Starts a git command on an executor, so that independent commands can run at once. */
  static CompletableFuture<String> start(Executor executor, Path root, String... arguments) {
    return CompletableFuture.supplyAsync(
        () -> {
          try {
            return run(root, arguments);
          } catch (IOException e) {
            throw new UncheckedIOException(e);
          }
        },
        executor);
  }

  /** Waits for a command that {@link #start} began, and fails as {@link #run} does. */
  static String await(CompletableFuture<String> command) throws IOException {
    try {
      return command.get();
    } catch (ExecutionException e) {
      if (e.getCause() instanceof UncheckedIOException failed) {
        throw failed.getCause();
      }
      throw new IOException(e.getCause());
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IOException("Interrupted while running git.", e);
    }
  }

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
