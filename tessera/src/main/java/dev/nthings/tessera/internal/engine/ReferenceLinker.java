package dev.nthings.tessera.internal.engine;

import dev.nthings.tessera.diagnostic.Location;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/// Turns expanded `ViewNode<M>`s into [LinkedNode]s once every identity of the expansion is bound,
/// checking sibling keys on the way. Each group is its own key namespace.
final class ReferenceLinker<M> {
  private final ViewState state;

  ReferenceLinker(ViewState state) {
    this.state = state;
  }

  /// Substitutes late slots, places tooltip companions after their invoker and folds references
  /// into attributes.
  List<LinkedNode<M>> link(ViewNode<M> node) {
    return linkChildren(List.of(node));
  }

  private List<LinkedNode<M>> linkChildren(List<ViewNode<M>> nodes) {
    if (nodes.isEmpty()) {
      return List.of();
    }
    if (nodes.size() == 1 && nodes.getFirst() instanceof LinkedNode.Text<M> text) {
      return List.of(text);
    }
    var siblings = new Siblings(new ArrayList<>(nodes.size()));
    nodes.forEach(siblings::link);
    return siblings.out;
  }

  /// One sibling list being linked, with its key namespace.
  private final class Siblings {
    private final List<LinkedNode<M>> out;

    /// Created at the first key: most sibling lists have none.
    private @Nullable Map<String, Location> keys;

    private Siblings(List<LinkedNode<M>> out) {
      this.out = out;
    }

    private void link(ViewNode<M> node) {
      switch (node) {
        case ViewNode.Slot<M> slot -> link(slot.content());
        case ViewNode.Empty<M> _ -> {}
        case LinkedNode.Special<M> special -> out.add(special);
        case LinkedNode.Text<M> text -> out.add(text);
        case ViewNode.Group<M> group -> link(group);
        case ViewNode.Tag<M> tag -> {
          out.add(linkTag(tag));
          var companion = tag.companion();
          if (companion != null) {
            link(companion);
          }
        }
      }
    }

    private void link(ViewNode.Group<M> group) {
      var key = group.key();
      if (key != null) {
        if (keys == null) {
          keys = new HashMap<>();
        }
        var location = group.location();
        if (group.children().size() == 1
            && group.children().getFirst() instanceof ViewNode.Tag<M> tag) {
          location = tag.location();
        }
        var first = keys.putIfAbsent(key, location);
        if (first != null) {
          state.report(
              location,
              "duplicate-key",
              "Duplicate sibling key '" + key + "'",
              "Give each child in this parent a distinct stable key.",
              first);
        }
      }
      out.add(new LinkedNode.Group<>(key, group.definition(), linkChildren(group.children())));
    }
  }

  private LinkedNode.Tag<M> linkTag(ViewNode.Tag<M> tag) {
    var attrs = tag.attributes();
    Set<String> unresolved = Set.of();
    if (!tag.references().isEmpty()) {
      var linked = new LinkedHashMap<>(attrs);
      var missing = new LinkedHashSet<String>();
      tag.references()
          .forEach((name, targets) -> {
            var usage = "<" + tag.tag().tagName() + " " + name + ">";
            var ids = new ArrayList<String>(targets.size());
            for (var target : targets) {
              var id = state.boundId(target, usage, tag.location());
              if (id != null) {
                ids.add(id);
              }
            }
            // Unresolved attributes cannot be validated; other nodes still can.
            if (ids.size() == targets.size()) {
              var value = String.join(" ", ids);
              var formatted =
                  name.equals("href")
                      ? "#" + fragment(value)
                      : switch (name) {
                        case "fill",
                            "stroke",
                            "clip-path",
                            "mask",
                            "filter",
                            "marker-start",
                            "marker-mid",
                            "marker-end" ->
                            "url(#" + fragment(value) + ")";
                        default -> value;
                      };
              linked.put(name, formatted);
            } else {
              linked.remove(name);
              missing.add(name);
            }
          });
      attrs = linked;
      unresolved = missing;
    }
    var tooltip = attrs.get("data-tessera-tooltip");
    if (tooltip != null && !unresolved.contains("aria-describedby")) {
      attrs = new LinkedHashMap<>(attrs);
      attrs.merge("aria-describedby", tooltip, (described, id) -> described + " " + id);
    }
    var linked =
        new LinkedNode.Tag<>(
            tag.tag(),
            tag.location(),
            tag.payload(),
            attrs,
            unresolved,
            linkChildren(tag.children()),
            tag.liveProperties(),
            LinkedNode.Defaults.NONE);
    return ControlLowerer.lower(linked, tag.initial(), state);
  }

  /// `id` as a URL fragment, percent-encoded as UTF-8, which browsers decode before matching the
  /// id. An id holds no whitespace, the one character form encoding writes differently.
  private static String fragment(String id) {
    return URLEncoder.encode(id, StandardCharsets.UTF_8);
  }
}
