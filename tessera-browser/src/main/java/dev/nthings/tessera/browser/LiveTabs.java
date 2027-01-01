package dev.nthings.tessera.browser;

import dev.nthings.tessera.components.ContentTabs;
import dev.nthings.tessera.core.Content;
import dev.nthings.tessera.foundation.FluentBuilder;
import dev.nthings.tessera.internal.components.WidgetBridge;
import dev.nthings.tessera.internal.widget.TabsController;
import java.util.Optional;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;

/// Adaptive tabs with retained selection and focus. Give the portable tabs an explicit scope id so
/// their keyed tabs and panels keep their identity across edits.
public final class LiveTabs extends BuiltinLiveComponent implements FluentBuilder<LiveTabs> {
  private final ContentTabs tabs;
  private boolean controlled;
  private @Nullable String selected;
  private Consumer<String> request = _ -> {};

  private LiveTabs(ContentTabs tabs) {
    this.tabs = tabs;
  }

  /// Adapts the portable labels, panels, enabled state and activation mode.
  public static LiveTabs of(ContentTabs tabs) {
    return new LiveTabs(tabs);
  }

  @Override
  public LiveTabs self() {
    return this;
  }

  /// Binds selection to an enabled key, or empty when there are no enabled tabs. An invalid
  /// selection rejects the candidate render.
  public LiveTabs bindSelection(Optional<String> selection) {
    controlled = true;
    selected = selection.orElse(null);
    return this;
  }

  /// Receives a user-requested selection. A bound selection changes only when a render supplies the
  /// new key. The browser root requests that render after this callback.
  public LiveTabs onSelectionRequest(Consumer<String> handler) {
    request = handler;
    return this;
  }

  @Override
  Content still() {
    return tabs;
  }

  @Override
  Content expand(LiveContext context) {
    return new WidgetScope(
        WidgetBridge.scope(tabs),
        scope -> {
          var parts = WidgetBridge.get().tabs(tabs, scope, controlled, selected);
          return LiveElement.of(parts.host())
              .widget(new TabsController.Binding(parts, controlled, request));
        });
  }
}
