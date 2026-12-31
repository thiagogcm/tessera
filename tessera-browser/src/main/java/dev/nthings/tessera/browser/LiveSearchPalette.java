package dev.nthings.tessera.browser;

import dev.nthings.tessera.components.SearchPalette;
import dev.nthings.tessera.core.Content;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.internal.components.WidgetBridge;
import dev.nthings.tessera.internal.widget.SearchController;

/// Search palette with a browser-owned query, matching results and keyboard navigation.
public final class LiveSearchPalette extends BuiltinLiveComponent {
  private final SearchPalette palette;

  private LiveSearchPalette(SearchPalette palette) {
    this.palette = palette;
  }

  /// Adapts the portable palette's result structure and styles.
  public static LiveSearchPalette of(SearchPalette palette) {
    return new LiveSearchPalette(palette);
  }

  /// Creates the palette's native modal invoker. A browser root does not handle the palette's
  /// shortcuts, so call [SearchPalette#shortcuts] without arguments to keep the button from
  /// advertising them.
  public TagElement triggerButton() {
    return palette.triggerButton();
  }

  @Override
  Content still() {
    return palette;
  }

  @Override
  Content expand(LiveContext context) {
    return new WidgetScope(
        WidgetBridge.scope(palette),
        _ -> {
          var parts = WidgetBridge.get().search(palette);
          return LiveElement.of(parts.host()).widget(new SearchController.Binding(parts));
        });
  }
}
