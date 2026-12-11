package org.dblock.frontrun;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Prints the JSON results of a JMH run as a Markdown table: {@code Summary <results.json>}. */
public final class Summary {
  private Summary() {}

  public static void main(String[] arguments) throws IOException {
    System.out.print(table(Files.readString(Path.of(arguments[0]))));
  }

  static String table(String json) {
    JsonArray results = new Gson().fromJson(json, JsonArray.class);
    StringBuilder table =
        new StringBuilder("| Benchmark | Size | Time | Error |\n| --- | --- | --- | --- |\n");
    List<JsonObject> sorted = new ArrayList<>();
    for (JsonElement result : results) {
      sorted.add(result.getAsJsonObject());
    }
    for (JsonObject result : sorted) {
      String name = result.get("benchmark").getAsString();
      name = name.substring(name.lastIndexOf('.', name.lastIndexOf('.') - 1) + 1);
      JsonObject params = result.getAsJsonObject("params");
      String tests =
          params == null || !params.has("tests")
              ? params == null ? "" : paramsText(params)
              : params.get("tests").getAsString();
      JsonObject metric = result.getAsJsonObject("primaryMetric");
      String unit = metric.get("scoreUnit").getAsString().replace("/op", "");
      table
          .append("| ")
          .append(name)
          .append(" | ")
          .append(tests)
          .append(" | ")
          .append(String.format(Locale.ROOT, "%.3f %s", metric.get("score").getAsDouble(), unit))
          .append(" | ")
          .append(error(metric.get("scoreError").getAsDouble()))
          .append(" |\n");
    }
    return table.toString();
  }

  private static String error(double error) {
    return Double.isNaN(error) ? "n/a" : String.format(Locale.ROOT, "%.3f", error);
  }

  private static String paramsText(JsonObject params) {
    List<String> parts = new ArrayList<>();
    params.entrySet().forEach(e -> parts.add(e.getKey() + "=" + e.getValue().getAsString()));
    return String.join(", ", parts);
  }
}
