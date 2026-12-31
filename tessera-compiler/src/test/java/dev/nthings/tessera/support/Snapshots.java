package dev.nthings.tessera.support;

import dev.nthings.tessera.core.Content;
import dev.nthings.tessera.core.TagName;
import dev.nthings.tessera.core.ViewContext;
import dev.nthings.tessera.diagnostic.Location;
import dev.nthings.tessera.internal.authoring.BackendContent;
import dev.nthings.tessera.internal.authoring.Interaction;
import dev.nthings.tessera.internal.css.StyleSheet;
import dev.nthings.tessera.internal.diagnostic.DiagnosticSink;
import dev.nthings.tessera.internal.engine.Placement;
import dev.nthings.tessera.internal.live.ViewRenderer;
import dev.nthings.tessera.internal.live.ViewSnapshot;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/// Live-render helpers for tests that inspect a linked view tree.
public final class Snapshots {
  private Snapshots() {}

  /// Renders portable `content` as a mounted view with page-level ids.
  public static ViewSnapshot<Void> render(Content content) {
    return render(content, "");
  }

  public static ViewSnapshot<Void> render(Content content, String scope) {
    return render(content, scope, new StyleSheet());
  }

  /// Renders `content` like a root turn after one that rendered `previous`.
  public static ViewSnapshot<Void> render(Content content, String scope, StyleSheet previous) {
    return ViewRenderer.<ViewContext, Void>render(_ -> content, scope, previous, new Portable());
  }

  /// The text of each embedded style rule of `snapshot`, in order.
  public static List<String> styleRules(ViewSnapshot<?> snapshot) {
    return snapshot.styleRules().stream().map(StyleSheet.Rule::css).toList();
  }

  /// A root whose elements keep no handlers.
  private record Portable() implements ViewRenderer.Backend<ViewContext, Void> {
    @Override
    public ViewContext context(ViewContext base) {
      return base;
    }

    @Override
    public @Nullable Placement<ViewContext, Void> placement(BackendContent content) {
      return null;
    }

    @Override
    public Void interact(Interaction interaction, @Nullable Void payload, ViewContext context) {
      throw new AssertionError("Handlers need the browser module");
    }

    @Override
    public void validate(
        Void payload,
        TagName tag,
        Map<String, String> attributes,
        Location location,
        DiagnosticSink reporter) {}
  }
}
