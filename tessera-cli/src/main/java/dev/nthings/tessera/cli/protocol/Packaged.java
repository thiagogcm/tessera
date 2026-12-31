package dev.nthings.tessera.cli.protocol;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;

/// Files and build metadata packaged with the CLI, readable from either process.
public final class Packaged {
  public static final Gson JSON =
      new GsonBuilder()
          .setObjectToNumberStrategy(com.google.gson.ToNumberPolicy.LONG_OR_DOUBLE)
          .disableHtmlEscaping()
          .serializeNulls()
          .create();
  public static final Build BUILD = read("build.json", Build.class);

  private Packaged() {}

  public record Build(String version, String revision) {
    public String link(String path) {
      return "https://github.com/thiagogcm/tessera/blob/" + revision + "/" + path;
    }
  }

  public static String source(String path) {
    try (var stream = Packaged.class.getResourceAsStream("/" + path)) {
      if (stream == null) {
        throw new IllegalStateException("Missing packaged file " + path);
      }
      return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
    } catch (IOException failure) {
      throw new UncheckedIOException(failure);
    }
  }

  public static <T> T read(String path, Class<T> type) {
    return JSON.fromJson(source(path), type);
  }
}
