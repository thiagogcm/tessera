package dev.nthings.tessera.wasm;

import dev.nthings.tessera.components.ContentTabs;
import dev.nthings.tessera.foundation.FluentBuilder;
import dev.nthings.tessera.internal.components.WidgetBridge;
import dev.nthings.tessera.internal.components.WidgetBridge.TabsParts;
import dev.nthings.tessera.wasm.TabSelection.Move;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;
import org.graalvm.webimage.api.JSObject;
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
  LiveContent expand(LiveContext context) {
    var controlled = this.controlled;
    var selection = selected;
    var request = this.request;
    return new WidgetScope(
        WidgetBridge.scope(tabs),
        scope -> {
          var parts = WidgetBridge.tabs(tabs, scope, controlled, selection);
          return LiveElement.of(parts.host())
              .widget(new Binding(parts, controlled, selection, request));
        });
  }

  private record Binding(
      TabsParts parts, boolean controlled, @Nullable String selection, Consumer<String> request)
      implements WidgetBinding {
    @Override
    public WidgetController create(JSObject node, BrowserRoot root) {
      return new Controller(node, root, this);
    }
  }

  /// The committed elements of one tab.
  private record Nodes(String key, JSObject button, JSObject panel) {}

  private static final class Controller extends WidgetController {
    private Binding binding;
    private List<Nodes> nodes = List.of();
    private TabSelection state;
    private @Nullable Nodes focusedBeforePatch;
    // The state the DOM shows, or null when a changed model may have rewritten the rendered
    // attributes of any tab, so the next apply writes every tab.
    private @Nullable TabSelection shown;

    Controller(JSObject node, BrowserRoot root, Binding binding) {
      super(node, root);
      this.binding = binding;
      state = TabSelection.of(tabs(binding.parts()), binding.parts().selected());
      listen(node, "click", this::click);
      listen(node, "keydown", this::navigate);
      listen(
          node,
          "focusout",
          event -> {
            if (nodesOf(WidgetDom.related(event)) == null) {
              state = state.withStop(state.selected());
              apply();
            }
          });
    }

    private static List<TabSelection.Tab> tabs(TabsParts parts) {
      return parts.tabs().stream()
          .map(tab -> new TabSelection.Tab(tab.key(), tab.enabled()))
          .toList();
    }

    @Override
    void beforePatch() {
      focusedBeforePatch = focusedItem(nodes, Nodes::button);
    }

    @Override
    void update(WidgetBinding next) {
      var parts = ((Binding) next).parts();
      var tabs = tabs(parts);
      // Equal tabs render the same keyed elements with the same attributes, so the patch left them
      // as `apply` wrote them; a changed rendered selection means it rewrote the selection.
      if (shown == null
          || !tabs.equals(state.tabs())
          || !Objects.equals(parts.selected(), binding.parts().selected())) {
        nodes =
            parts.tabs().stream()
                .map(
                    tab -> new Nodes(tab.key(), root.resolve(tab.tab()), root.resolve(tab.panel())))
                .toList();
        shown = null;
      }
      binding = (Binding) next;
      var previous = state;
      state =
          binding.controlled()
              ? TabSelection.of(tabs, binding.selection())
              : previous.withTabs(tabs);
      var focused = focusToRestore(focusedBeforePatch, Nodes::button);
      focusedBeforePatch = null;
      if (focused != null) {
        state = previous.withFocus(state, focused.key());
      }
      apply();
      var stop = state.stop();
      if (focused != null && stop != null) {
        WidgetDom.focus(button(stop));
      }
    }

    private JSObject button(String key) {
      return nodes.stream().filter(tab -> tab.key().equals(key)).findFirst().orElseThrow().button();
    }

    private @Nullable Nodes nodesOf(@Nullable JSObject button) {
      if (button == null) {
        return null;
      }
      return nodes.stream()
          .filter(tab -> WidgetDom.same(tab.button(), button))
          .findFirst()
          .orElse(null);
    }

    /// The key of the enabled tab `event` happened on, or `null`.
    private @Nullable String eventTab(JSObject event) {
      var target = nodesOf(WidgetDom.closest(event, "[role=tab]"));
      return target != null && state.tabs().contains(new TabSelection.Tab(target.key(), true))
          ? target.key()
          : null;
    }

    private void click(JSObject event) {
      if (!Dom.flag(event, "defaultPrevented")) {
        var key = eventTab(event);
        if (key != null) {
          select(key);
        }
      }
    }

    private void navigate(JSObject event) {
      if (WidgetDom.skipKey(event)) {
        return;
      }
      var from = eventTab(event);
      var move = from == null ? null : move(Dom.eventString(event, "key"));
      if (from == null || move == null) {
        return;
      }
      Dom.preventDefault(event);
      var target = state.target(from, move);
      Dom.focus(button(target));
      if (binding.parts().manual()) {
        state = state.withStop(target);
        apply();
      } else {
        select(target);
      }
    }

    /// The move `key` asks for; the arrows follow the visual order.
    private @Nullable Move move(String key) {
      return switch (key) {
        case "Home" -> Move.FIRST;
        case "End" -> Move.LAST;
        case "ArrowLeft" -> WidgetDom.rtl(node) ? Move.NEXT : Move.PREVIOUS;
        case "ArrowRight" -> WidgetDom.rtl(node) ? Move.PREVIOUS : Move.NEXT;
        default -> null;
      };
    }

    private void select(String key) {
      var changed = !key.equals(state.selected());
      state = binding.controlled() ? state.withStop(key) : state.select(key);
      apply();
      if (changed) {
        notifyApplication(() -> binding.request().accept(key));
      }
    }

    /// Shows the selection and tab stop, writing only the tabs whose state changed.
    private void apply() {
      var before = shown;
      if (state.equals(before)) {
        return;
      }
      for (var tab : nodes) {
        var active = tab.key().equals(state.selected());
        if (before == null || active != tab.key().equals(before.selected())) {
          Dom.attribute(tab.button(), "aria-selected", Boolean.toString(active));
          WidgetDom.hidden(tab.panel(), !active);
        }
        var stop = tab.key().equals(state.stop());
        if (before == null || stop != tab.key().equals(before.stop())) {
          Dom.attribute(tab.button(), "tabindex", stop ? "0" : "-1");
        }
      }
      shown = state;
    }
  }
}
