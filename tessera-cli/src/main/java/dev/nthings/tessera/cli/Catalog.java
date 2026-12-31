package dev.nthings.tessera.cli;

import dev.nthings.tessera.cli.protocol.Packaged;
import java.net.URISyntaxException;
import java.nio.file.Path;
import java.util.List;

final class Catalog {

  private Catalog() {}

  static Path libraries() throws URISyntaxException {
    return library(Catalog.class).resolveSibling(".").normalize();
  }

  /// The packaged library that contains the type.
  static Path library(Class<?> type) throws URISyntaxException {
    return Path.of(type.getProtectionDomain().getCodeSource().getLocation().toURI());
  }

  record Symbol(String name, String module, List<String> members, List<String> factories) {
    List<Signature> signatures() {
      return List.of(Packaged.read("symbols/" + name + ".json", Signature[].class));
    }
  }

  record Signature(String member, String declaration, List<String> examples) {}

  static List<Symbol> types() {
    return List.of(Packaged.read("symbols.json", Symbol[].class));
  }
}
