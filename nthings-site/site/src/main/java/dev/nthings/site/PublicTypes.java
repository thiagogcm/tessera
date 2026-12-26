package dev.nthings.site;

import dev.nthings.site.content.Project;
import dev.nthings.site.examples.Card;
import dev.nthings.site.examples.Mark;
import dev.nthings.site.examples.Surface;
import dev.nthings.site.lab.search.Entry;
import dev.nthings.site.ui.Types;
import dev.nthings.tessera.components.Link;
import dev.nthings.tessera.core.ElementRef;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/// The page with the public types of a project.
final class PublicTypes {
  private final Project project;

  /// The types by qualified name, and the names that a link to one can use.
  private final Map<String, Surface.Type> types = new HashMap<>();

  private final Map<String, String> anchors = new HashMap<>();
  private final Map<String, Link> declarations = new HashMap<>();

  PublicTypes(Project project) {
    this.project = project;
    var taken = new HashMap<String, String>();
    for (var group : project.surface().packages()) {
      for (var type : group.types()) {
        types.put(type.qualifiedName(), type);
        var isFirst = taken.putIfAbsent(type.name(), type.qualifiedName()) == null;
        var anchor = isFirst ? type.name() : type.qualifiedName();
        anchors.put(type.qualifiedName(), anchor);
        var link = new Link(path(project) + "#" + anchor, anchor);
        Stream.concat(Stream.of(type.card()), type.members().stream())
            .map(Card::reference)
            .filter(Objects::nonNull)
            .forEach(ref -> declarations.putIfAbsent(ref.url(), link));
      }
    }
  }

  static String path(Project project) {
    return project.path() + "types/";
  }

  int count() {
    return types.size();
  }

  /// Match exact declaration locations, since two packages can expose the same simple name and a
  /// generic method's signature can vary with the receiver in the example.
  List<Link> usedBy(List<Mark> marks) {
    return marks.stream()
        .map(mark -> mark.card().reference())
        .filter(Objects::nonNull)
        .map(ref -> declarations.get(ref.url()))
        .filter(Objects::nonNull)
        .distinct()
        .toList();
  }

  Types content() {
    var packages = project.surface().packages();
    var shared = shared(packages.stream().map(Surface.Package::name).toList());
    return new Types(
        packages.stream()
            .map(group ->
                new Types.Group(
                    shared.isEmpty()
                        ? group.name()
                        : group.name().equals(shared)
                            ? project.title()
                            : group.name().substring(shared.length() + 1),
                    group.name(),
                    group.module(),
                    group.about(),
                    group.types().stream().map(this::row).toList()))
            .toList());
  }

  /// Each type as something to find: what it is for, its declaration and its members.
  List<Entry> entries() {
    return project.surface().packages().stream()
        .flatMap(group -> group.types().stream())
        .map(type ->
            new Entry(
                Entry.Kind.TYPE,
                type.name(),
                path(project) + "#" + anchors.get(type.qualifiedName()),
                project.title() + ", " + type.card().home(),
                Stream.concat(Stream.of(type.card()), type.members().stream())
                    .map(PublicTypes::text)
                    .collect(Collectors.joining(" "))))
        .toList();
  }

  private static String text(Card card) {
    return (card.about().stream().map(Card.Text::content).collect(Collectors.joining())
            + " "
            + card.signature().replaceAll("\\s+", " "))
        .strip();
  }

  /// The package that all of `names` are in, or are.
  static String shared(List<String> names) {
    var shared = names.getFirst();
    while (true) {
      var at = shared;
      if (names.stream().allMatch(name -> (name + ".").startsWith(at + "."))) {
        return at;
      }
      int dot = shared.lastIndexOf('.');
      if (dot < 0) {
        return "";
      }
      shared = shared.substring(0, dot);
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
    var card = type.card();
    return project.guide(card).stream()
        .map(doc -> new Link(project.href(Objects.requireNonNull(card.guide())), doc.title()))
        .toList();
  }

  /// The pages with a compiled example that uses `type` or one of its members.
  private List<Link> examples(Surface.Type type) {
    var files =
        Stream.concat(Stream.of(type.card()), type.members().stream())
            .flatMap(card -> Stream.ofNullable(card.reference()))
            .flatMap(reference -> project.examples().pages(reference.url()).stream())
            .distinct()
            .toList();
    return project.pages().stream()
        .filter(page -> files.contains(page.file()))
        .map(project::link)
        .toList();
  }
}
