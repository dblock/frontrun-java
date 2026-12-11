package org.dblock.frontrun;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class GitTest {
  @TempDir Path root;

  @Test
  void runsSeveralCommandsAtOnceAndReturnsEachOutput() throws Exception {
    Git.run(root, "init", "-q", "-b", "master");
    ExecutorService executor = Executors.newFixedThreadPool(4);
    try {
      CompletableFuture<String> branch =
          Git.start(executor, root, "symbolic-ref", "--short", "HEAD");
      CompletableFuture<String> top = Git.start(executor, root, "rev-parse", "--show-toplevel");
      assertEquals("master", Git.await(branch).strip());
      assertEquals(
          root.toRealPath().toString(), Path.of(Git.await(top).strip()).toRealPath().toString());
    } finally {
      executor.shutdownNow();
    }
  }

  @Test
  void aFailingCommandFailsWithGitsMessageWhenAwaited() throws Exception {
    ExecutorService executor = Executors.newSingleThreadExecutor();
    try {
      CompletableFuture<String> failing =
          Git.start(executor, root, "rev-parse", "--verify", "nothing");
      IOException failure = assertThrows(IOException.class, () -> Git.await(failing));
      assertTrue(failure.getMessage().contains("failed"), failure.getMessage());
    } finally {
      executor.shutdownNow();
    }
  }

  @Test
  void aCommandThatFailsForAnotherReasonIsWrapped() {
    CompletableFuture<String> broken =
        CompletableFuture.failedFuture(new IllegalStateException("No."));
    IOException failure = assertThrows(IOException.class, () -> Git.await(broken));
    assertTrue(failure.getCause() instanceof IllegalStateException);
  }

  @Test
  void anInterruptedWaitFailsAndKeepsTheInterrupt() {
    CompletableFuture<String> never = new CompletableFuture<>();
    Thread.currentThread().interrupt();
    try {
      assertThrows(IOException.class, () -> Git.await(never));
      assertTrue(Thread.currentThread().isInterrupted());
    } finally {
      Thread.interrupted();
    }
  }

  @Test
  void aRepositoryWithoutCommitsHasNoHead() throws IOException {
    Git.run(root, "init", "-q", "-b", "master");
    assertThrows(IOException.class, () -> Git.run(root, "rev-parse", "--show-toplevel", "HEAD"));
  }
}
