package dev.nthings.tessera.cli;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;

final class Catalog {
  static final Gson JSON =
      new GsonBuilder()
          .setObjectToNumberStrategy(com.google.gson.ToNumberPolicy.LONG_OR_DOUBLE)
          .disableHtmlEscaping()
          .serializeNulls()
          .create();
  static final Build BUILD = read("build.json", Build.class);

  private Catalog() {}

  static Path libraries() throws URISyntaxException {
    return Path.of(Catalog.class.getProtectionDomain().getCodeSource().getLocation().toURI())
        .resolveSibling(".")
        .normalize();
  }

  record Build(String version, String revision) {
    String link(String path) {
      return "https://github.com/thiagogcm/tessera/blob/" + revision + "/" + path;
    }
  }

  record Symbol(String name, String module, List<String> members, List<String> factories) {
    List<Signature> signatures() {
      return List.of(read("symbols/" + name + ".json", Signature[].class));
    }
  }

  record Signature(String member, String declaration, List<String> examples) {}

  static List<Symbol> types() {
    return List.of(read("symbols.json", Symbol[].class));
  }

  static String source(String path) {
    try (var stream = Catalog.class.getResourceAsStream("/" + path)) {
      if (stream == null) {
        throw new IllegalStateException("Missing packaged file " + path);
      }
      return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
    } catch (IOException failure) {
      throw new UncheckedIOException(failure);
    }
  }

  static <T> T read(String path, Class<T> type) {
    return JSON.fromJson(source(path), type);
  }
}
