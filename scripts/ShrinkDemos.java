import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * Shrinks new demo recordings in place without visible loss, once after recording. Run it from the repository root.
 *
 * <p>Usage: {@code java scripts/ShrinkDemos.java}
 *
 * <p>It needs ffmpeg and gifsicle. Running it again on shrunk files loses quality, so run it only on new recordings.
 */
public class ShrinkDemos {
  public static void main(String[] arguments) throws Exception {
    List<Path> demos;
    try (Stream<Path> directories = Files.list(Path.of("demos"))) {
      demos =
          directories
              .filter(Files::isDirectory)
              .filter(directory -> Files.exists(directory.resolve("demo.mp4")) || Files.exists(directory.resolve("demo.gif")))
              .sorted()
              .toList();
    }
    if (demos.isEmpty()) {
      System.err.println("There are no demo recordings in demos/.");
      System.exit(1);
    }

    for (Path directory : demos) {
      Path mp4 = directory.resolve("demo.mp4");
      if (Files.exists(mp4)) {
        String counted = run("ffprobe", "-v", "error", "-count_frames", "-show_entries", "stream=nb_read_frames", "-of", "csv=p=0", mp4.toString()).strip();
        int frames = counted.matches("\\d+") ? Integer.parseInt(counted) : 0;
        if (frames <= 0) {
          System.err.println("Cannot count the frames in " + mp4 + ".");
          System.exit(1);
        }

        // Drop exact repeats of the previous frame, but keep the last frame so the video ends at the same time.
        String graph = "[0:v]split[a][b];[a]mpdecimate=hi=64:lo=64:frac=0[d];[b]select='eq(n\\," + (frames - 1) + ")'[l];[d][l]interleave";
        Path output = directory.resolve("demo.min.mp4");
        shrink(
            mp4,
            output,
            () ->
                run(
                    "ffmpeg", "-loglevel", "error", "-y", "-i", mp4.toString(), "-filter_complex", graph, "-fps_mode", "vfr",
                    "-c:v", "libx264", "-preset", "veryslow", "-tune", "animation", "-bf", "0", "-crf", "20",
                    "-pix_fmt", "yuv420p", "-movflags", "+faststart", "-an", output.toString()));
      }

      Path gif = directory.resolve("demo.gif");
      if (Files.exists(gif)) {
        Path output = directory.resolve("demo.min.gif");
        shrink(gif, output, () -> run("gifsicle", "-O3", "--lossy=20", "-o", output.toString(), gif.toString()));
      }
    }
  }

  /** Writes a smaller copy with the command, then replaces the file with it. */
  private static void shrink(Path file, Path output, Runnable command) throws IOException {
    long before = Files.size(file);
    command.run();
    Files.move(output, file, StandardCopyOption.REPLACE_EXISTING);
    System.out.println(file + ": " + before / 1024 + " KB to " + Files.size(file) / 1024 + " KB.");
  }

  private static String run(String... command) {
    try {
      Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
      String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
      int exit = process.waitFor();
      if (exit != 0) {
        throw new IllegalStateException(String.join(" ", new ArrayList<>(List.of(command))) + " failed with " + exit + ":\n" + output);
      }
      return output;
    } catch (IOException | InterruptedException e) {
      throw new IllegalStateException(e);
    }
  }
}
