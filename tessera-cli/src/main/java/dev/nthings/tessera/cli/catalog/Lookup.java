package dev.nthings.tessera.cli.catalog;

import dev.nthings.tessera.cli.catalog.Catalog.Signature;
import dev.nthings.tessera.cli.catalog.Catalog.Symbol;
import dev.nthings.tessera.cli.protocol.Reply;
import java.util.List;
import java.util.function.Predicate;
import javax.lang.model.SourceVersion;

/// Find an exported type, a member or a task in the packaged index.
public final class Lookup {
  private static final int PAGE = 40;

  private Lookup() {}

  private record Page(
      String kind,
      String owner,
      String module,
      int total,
      int offset,
      List<String> items,
      String guidance) {}

  public static Reply find(String query, int offset) {
    if (offset < 0) {
      return Reply.usage("Use a nonnegative offset.");
    }
    if (query.isEmpty()) {
      return Example.list();
    }
    var types = Catalog.types();
    if (query.startsWith("*.")) {
      var name = query.substring(2);
      if (!SourceVersion.isIdentifier(name)) {
        return Reply.usage("Use an exact member name, for example *.scopeStyles");
      }
      return page(
          query,
          offset,
          "owners",
          List.of(),
          "",
          "",
          types.stream()
              .filter(t -> t.members().contains(name))
              .map(t -> t.name() + "." + name)
              .toList());
    }
    var candidates = matches(types, query);
    var pattern = "";
    int dot = query.lastIndexOf('.');
    if (candidates.isEmpty() && dot > 0) {
      candidates = matches(types, query.substring(0, dot));
      pattern = query.substring(dot + 1);
      if (pattern.isEmpty()) {
        return Reply.usage("Give a member name or use Type.*");
      }
    }
    Predicate<String> match = matching(pattern);
    if (candidates.size() > 1 && !pattern.isEmpty()) {
      var owners = candidates.stream().filter(t -> t.members().stream().anyMatch(match)).toList();
      if (!owners.isEmpty()) {
        candidates = owners;
      }
    }
    if (candidates.size() > 1) {
      String suffix = pattern.isEmpty() ? "" : "." + pattern;
      return Reply.fail(
          3,
          "api.ambiguous",
          "Qualify " + query + " with its owner.",
          candidates.stream().map(t -> Reply.command("api", t.name() + suffix)).toList());
    }
    if (candidates.isEmpty()) {
      if (!query.contains(".")) {
        var task = Example.search(query);
        if (task.isPresent()) {
          return task.orElseThrow();
        }
      }
      return Reply.fail(
          3,
          "api.notFound",
          "No matching type or task for " + query,
          List.of(Reply.command("examples", "list")));
    }
    var symbol = candidates.getFirst();
    if (pattern.isEmpty()) {
      String simple = symbol.name().substring(symbol.name().lastIndexOf('.') + 1);
      var entries = new java.util.ArrayList<String>();
      if (symbol.members().contains(simple) || !symbol.factories().isEmpty()) {
        symbol.signatures().stream()
            .filter(m -> m.member().equals(simple) || symbol.factories().contains(m.member()))
            .sorted(java.util.Comparator.comparing(m -> !m.member().equals(simple)))
            .map(Signature::declaration)
            .forEach(entries::add);
      }
      symbol.members().stream()
          .filter(name -> !name.equals(simple) && !symbol.factories().contains(name))
          .forEach(entries::add);
      return page(query, offset, "members", List.of(), symbol.name(), symbol.module(), entries);
    }
    var signatures = symbol.signatures().stream().filter(s -> match.test(s.member())).toList();
    var items = signatures.stream().map(Signature::declaration).toList();
    if (items.isEmpty()) {
      var task = Example.search(query);
      if (task.isPresent()) {
        return task.orElseThrow();
      }
      String prefix = pattern.substring(0, Math.min(3, pattern.length()));
      String suggestion =
          symbol.members().stream().anyMatch(m -> m.startsWith(prefix)) ? "." + prefix + "*" : "";
      return Reply.fail(
          3,
          "api.memberNotFound",
          "No accessible member " + query,
          List.of(Reply.command("api", symbol.name() + suggestion)));
    }
    var direct = signatures.stream().flatMap(s -> s.examples().stream()).distinct().toList();
    return page(query, offset, "signatures", direct, symbol.name(), symbol.module(), items);
  }

  private static Predicate<String> matching(String pattern) {
    if (pattern.endsWith("*")) {
      String prefix = pattern.substring(0, pattern.length() - 1);
      return name -> name.startsWith(prefix);
    }
    return pattern::equals;
  }

  private static List<Symbol> matches(List<Symbol> symbols, String name) {
    return symbols.stream()
        .filter(t -> t.name().equals(name) || t.name().endsWith("." + name))
        .toList();
  }

  private static Reply page(
      String query,
      int offset,
      String kind,
      List<String> direct,
      String owner,
      String module,
      List<String> all) {
    if (all.isEmpty() && kind.equals("owners")) {
      return Reply.fail(
          3, "api.memberNotFound", "No accessible member " + query, List.of(Reply.command("api")));
    }
    if (offset > 0 && offset >= all.size()) {
      return Reply.usage("Offset exceeds the results for " + query);
    }
    int limit = Math.min(offset + PAGE, all.size());
    var items = all.subList(offset, limit);
    var header = owner.isEmpty() ? "" : "import " + owner + ";\nrequires " + module + ";\n";
    var tasks =
        Example.summaries().stream()
            .filter(t -> t.types().contains(owner) || direct.contains(t.name()))
            .sorted(java.util.Comparator.comparing(t -> !direct.contains(t.name())))
            .limit(3)
            .toList();
    String guidance = tasks.size() == 1 ? tasks.getFirst().guidance() : "";
    var reply =
        Reply.ok(
            new Page(kind, owner, module, all.size(), offset, items, guidance),
            header + String.join("\n", items) + (guidance.isEmpty() ? "" : "\n" + guidance));
    if (limit < all.size()) {
      reply = reply.then(Reply.command("api", query, "--offset", Integer.toString(limit)));
    }
    for (var task : tasks) {
      reply = reply.then(Reply.command("examples", "show", task.name()));
    }
    return reply;
  }
}
