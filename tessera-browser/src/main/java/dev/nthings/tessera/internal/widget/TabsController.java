package dev.nthings.tessera.internal.widget;

import dev.nthings.tessera.internal.components.WidgetBridge.TabsParts;
import dev.nthings.tessera.internal.dom.Dom;
import dev.nthings.tessera.internal.dom.WidgetDom;
import dev.nthings.tessera.internal.mount.MountedRoot;
import dev.nthings.tessera.internal.mount.WidgetBinding;
import dev.nthings.tessera.internal.mount.WidgetController;
import dev.nthings.tessera.internal.widget.TabSelection.Move;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import org.graalvm.webimage.api.JSObject;
import org.jspecify.annotations.Nullable;

/// Selects tabs and moves focus between them for their live adapter.
public final class TabsController extends WidgetController {

  /// What the adapter configured: the rendered `parts`, whether the application owns the selection,
  /// and its handler of a selection request.
  public record Binding(TabsParts parts, boolean controlled, Consumer<String> request)
      implements WidgetBinding {

    @Override
    public WidgetController create(JSObject node, MountedRoot root) {
      return new TabsController(node, root, this);
    }
  }

  /// The committed elements of one tab.
  private record Nodes(String key, boolean enabled, JSObject button, JSObject panel) {}

  private Binding binding;
  private List<Nodes> nodes = List.of();
  private TabSelection state;
  private @Nullable Nodes focusedBeforePatch;
  // The state the DOM shows, or null when a changed model may have rewritten the rendered
  // attributes of any tab, so the next apply writes every tab.
  private @Nullable TabSelection shown;

  TabsController(JSObject node, MountedRoot root, Binding binding) {
    super(node, root);
    this.binding = binding;
    state = TabSelection.of(tabs(binding.parts()), binding.parts().selected());
    listen(node, "click", this::click);
    listen(node, "keydown", this::navigate);
    listen(node, "beforematch", this::reveal);
    listen(
        node,
        "focusout",
        event -> {
          if (nodesOf(Dom.object(event, "relatedTarget")) == null) {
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
  protected void beforePatch() {
    focusedBeforePatch = focusedItem(nodes, Nodes::button);
  }

  @Override
  protected void update(WidgetBinding next) {
    var parts = ((Binding) next).parts();
    var tabs = tabs(parts);
    // Equal tabs render the same keyed elements with the same attributes, so the patch left them
    // as `apply` wrote them; a changed rendered selection means it rewrote the selection.
    if (shown == null
        || ((Binding) next).controlled() != binding.controlled()
        || !tabs.equals(state.tabs())
        || !Objects.equals(parts.selected(), binding.parts().selected())) {
      nodes =
          parts.tabs().stream()
              .map(tab ->
                  new Nodes(
                      tab.key(), tab.enabled(), root.resolve(tab.tab()), root.resolve(tab.panel())))
              .toList();
      shown = null;
    }
    binding = (Binding) next;
    var previous = state;
    state =
        binding.controlled() ? TabSelection.of(tabs, parts.selected()) : previous.withTabs(tabs);
    var focused = focusToRestore(focusedBeforePatch, Nodes::button);
    focusedBeforePatch = null;
    if (focused != null) {
      state = previous.withFocus(state, focused.key());
    }
    apply();
    var stop = state.stop();
    if (focused != null && stop != null) {
      Dom.returnFocus(button(stop));
    }
  }

  private JSObject button(String key) {
    return nodes.stream().filter(tab -> tab.key().equals(key)).findFirst().orElseThrow().button();
  }

  private @Nullable Nodes nodesOf(@Nullable JSObject button) {
    return itemAt(nodes, Nodes::button, button);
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

  /// Selects the tab whose closed panel the browser is about to show, because find in page or a
  /// link reached its content.
  private void reveal(JSObject event) {
    var target = itemAt(nodes, Nodes::panel, Dom.object(event, "target"));
    if (target != null) {
      select(target.key());
    }
  }

  private void navigate(JSObject event) {
    if (WidgetDom.skip(event)) {
      return;
    }
    var from = eventTab(event);
    var move = from == null ? null : move(Dom.string(event, "key"));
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
      root.update(() -> binding.request().accept(key)).run();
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
        Dom.attribute(tab.panel(), "tabindex", active ? "0" : "-1");
        if (active) {
          Dom.removeAttribute(tab.panel(), "hidden");
          Dom.removeAttribute(tab.panel(), "aria-hidden");
        } else {
          // A findable panel keeps its box, which assistive technology would announce as empty.
          Dom.attribute(tab.panel(), "aria-hidden", "true");
          // The browser opens a findable panel by itself, which a bound selection may refuse.
          Dom.attribute(
              tab.panel(), "hidden", tab.enabled() && !binding.controlled() ? "until-found" : "");
        }
      }
      var stop = tab.key().equals(state.stop());
      if (before == null || stop != tab.key().equals(before.stop())) {
        Dom.attribute(tab.button(), "tabindex", stop ? "0" : "-1");
      }
    }
    shown = state;
  }
}
