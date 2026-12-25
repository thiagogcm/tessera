package dev.nthings.site;

import dev.nthings.site.content.Project;
import dev.nthings.site.examples.Surface;
import dev.nthings.site.ui.Types;
import dev.nthings.tessera.components.Link;
import dev.nthings.tessera.core.ElementRef;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;

/// The page with the public types of a project.
final class PublicTypes {
  private final Project project;
  private final UnaryOperator<String> resolver;

  /// The types by qualified name, and the names that a link to one can use.
  private final Map<String, Surface.Type> types = new HashMap<>();

  private final Map<String, String> anchors = new HashMap<>();

  /// `resolver` maps links between the files of the documentation.
  PublicTypes(Project project, UnaryOperator<String> resolver) {
    this.project = project;
    this.resolver = resolver;
    var taken = new HashMap<String, String>();
    for (var group : project.surface().packages()) {
      for (var type : group.types()) {
        types.put(type.qualifiedName(), type);
        var isFirst = taken.putIfAbsent(type.name(), type.qualifiedName()) == null;
        anchors.put(type.qualifiedName(), isFirst ? type.name() : type.qualifiedName());
      }
    }
  }

  static String path(Project project) {
    return project.path() + "types/";
  }

  int count() {
    return types.size();
  }

  Types content() {
    var packages = project.surface().packages();
    var shared = shared(packages.stream().map(Surface.Package::name).toList());
    return new Types(
        packages.stream()
            .map(group ->
                new Types.Group(
                    group.name().substring(shared.length()).isEmpty()
                        ? project.title()
                        : group.name().substring(shared.length() + 1),
                    group.name(),
                    group.module(),
                    group.about(),
                    group.types().stream().map(this::row).toList()))
            .toList());
  }

  /// The package that all of `names` are in, or are.
  private static String shared(List<String> names) {
    var shared = names.getFirst();
    while (true) {
      var at = shared;
      if (names.stream().allMatch(name -> (name + ".").startsWith(at + "."))) {
        return at;
      }
      shared = shared.substring(0, Math.max(0, shared.lastIndexOf('.')));
    }
  }

  private Types.Row row(Surface.Type type) {
    var card = type.card();
    var reference = Objects.requireNonNull(card.reference());
    var relations = new ArrayList<Types.Relation>();
    add(relations, "Is a kind of", links(type.parents()));
    add(relations, "Permits", links(type.permits()));
    add(relations, "Explained in", guides(type));
    add(relations, "In examples of", examples(type));
    add(relations, "Declared in", List.of(new Link(reference.url(), reference.label())));
    return new Types.Row(
        ElementRef.page(Objects.requireNonNull(anchors.get(type.qualifiedName()))),
        type.name(),
        card,
        relations,
        type.members());
  }

  private static void add(List<Types.Relation> relations, String label, List<Link> links) {
    if (!links.isEmpty()) {
      relations.add(new Types.Relation(label, links));
    }
  }

  private List<Link> links(List<String> names) {
    return names.stream()
        .map(name ->
            new Link("#" + anchors.get(name), Objects.requireNonNull(types.get(name), name).name()))
        .toList();
  }

  private List<Link> guides(Surface.Type type) {
    var guide = type.card().guide();
    return guide == null
        ? List.of()
        : project.docs().stream()
            .filter(doc -> guide.startsWith(doc.file() + ".md"))
            .map(doc -> new Link(resolver.apply(guide), doc.title()))
            .toList();
  }

  /// The pages with a compiled example that uses `type` or one of its members.
  private List<Link> examples(Surface.Type type) {
    var pages =
        Stream.concat(Stream.of(type.card()), type.members().stream())
            .flatMap(card -> Stream.ofNullable(card.reference()))
            .flatMap(reference -> project.examples().pages(reference.url()).stream())
            .distinct()
            .toList();
    var links = new ArrayList<Link>();
    if (pages.contains(project.overview().file())) {
      links.add(new Link(project.path(), "Overview"));
    }
    project.docs().stream()
        .filter(doc -> pages.contains(doc.file()))
        .forEach(doc -> links.add(new Link(project.path(doc), doc.title())));
    return links;
  }
}
