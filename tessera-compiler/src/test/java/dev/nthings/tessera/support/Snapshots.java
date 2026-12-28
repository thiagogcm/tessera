package dev.nthings.tessera.support;

import dev.nthings.tessera.components.ThemeContrast;
import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.core.ViewContext;
import dev.nthings.tessera.internal.css.StyleSheet;
import dev.nthings.tessera.internal.engine.LinkedNode;
import dev.nthings.tessera.internal.engine.Placement;
import dev.nthings.tessera.internal.live.ViewRenderer;
import dev.nthings.tessera.internal.live.ViewSnapshot;
import java.util.List;
import java.util.stream.Stream;

/// Live-render helpers for tests that inspect a linked view tree.
public final class Snapshots {
  private Snapshots() {}

  /// Renders portable `content` as a mounted view with page-level ids.
  public static ViewSnapshot<Void> render(IntoElement content) {
    return render(content, "");
  }

  public static ViewSnapshot<Void> render(IntoElement content, String scope) {
    return render(content, scope, new StyleSheet());
  }

  /// Renders `content` like a root turn after one that rendered `previous`.
  public static ViewSnapshot<Void> render(IntoElement content, String scope, StyleSheet previous) {
    var node = new Placement.Portable<ViewContext, Void>(content.intoElement());
    return ViewRenderer.render(
        _ -> node, scope, previous, base -> base, (_, _, _, _, _) -> {}, ThemeContrast::check);
  }

  /// The text of each embedded style rule of `snapshot`, in order.
  public static List<String> styleRules(ViewSnapshot<?> snapshot) {
    return snapshot.styleRules().stream().map(StyleSheet.Rule::css).toList();
  }

  /// Every tag in document order, looking through groups.
  public static Stream<LinkedNode.Tag<?>> tags(List<? extends LinkedNode<?>> nodes) {
    return nodes.stream()
        .flatMap(node ->
            switch (node) {
              case LinkedNode.Tag<?> tag -> Stream.concat(Stream.of(tag), tags(tag.children()));
              case LinkedNode.Group<?> group -> tags(group.children());
              case LinkedNode.Text<?> _, LinkedNode.Special<?> _ -> Stream.empty();
            });
  }
}
