package dev.nthings.tessera.cli.catalog;

import dev.nthings.tessera.cli.protocol.Packaged;
import java.util.List;

/// The exported API that the build indexed.
public final class Catalog {

  private Catalog() {}

  public record Symbol(String name, String module, List<String> members, List<String> factories) {
    List<Signature> signatures() {
      return List.of(Packaged.read("symbols/" + name + ".json", Signature[].class));
    }
  }

  public record Signature(String member, String declaration, List<String> examples) {}

  public static List<Symbol> types() {
    return List.of(Packaged.read("symbols.json", Symbol[].class));
  }
}
