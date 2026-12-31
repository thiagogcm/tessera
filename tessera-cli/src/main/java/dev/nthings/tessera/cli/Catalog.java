package dev.nthings.tessera.cli;

import dev.nthings.tessera.cli.protocol.Packaged;
import java.util.List;

final class Catalog {

  private Catalog() {}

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
