package dev.nthings.tessera.browser;

import dev.nthings.tessera.browser.event.Events;
import dev.nthings.tessera.css.Declarations;
import dev.nthings.tessera.diagnostic.Diagnostic;
import dev.nthings.tessera.diagnostic.Location;
import dev.nthings.tessera.diagnostic.SourceLocation;
import dev.nthings.tessera.internal.authoring.BackendContent;
import dev.nthings.tessera.internal.authoring.Interaction;
import dev.nthings.tessera.internal.authoring.TagData;
import dev.nthings.tessera.internal.css.StyleSheet;
import dev.nthings.tessera.internal.diagnostic.SourceAttributes;
import dev.nthings.tessera.internal.diagnostic.WebImageCapture;
import dev.nthings.tessera.internal.engine.ExpansionContext;
import dev.nthings.tessera.internal.engine.LinkedNode;
import dev.nthings.tessera.internal.engine.Placement;
import dev.nthings.tessera.internal.engine.ViewExpansion;
import dev.nthings.tessera.internal.engine.ViewNode;
import dev.nthings.tessera.internal.engine.ViewScope;
import dev.nthings.tessera.internal.mount.EventListener;
import dev.nthings.tessera.internal.mount.LiveBehavior;
import dev.nthings.tessera.internal.mount.ViewException;
import dev.nthings.tessera.internal.mount.ViewSnapshot;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/// Expands a candidate tree without touching the currently committed DOM or effects.
final class LivePass extends ViewExpansion<LiveContext, LiveBehavior> {
  private final Supplier<BrowserRoot> owner;

  LivePass(String scope, StyleSheet previous, Supplier<BrowserRoot> owner) {
    super(new StyleSheet(previous), ViewScope.host(scope));
    this.owner = owner;
  }

  ViewSnapshot render(LiveComponent view) {
    var nodes = expandRoot(view::expand);
    var diagnostics = state.diagnostics();
    if (!diagnostics.isEmpty()) {
      throw new ViewException(diagnostics);
    }
    return new ViewSnapshot(nodes, styles, state.references(), state.ids());
  }

  @Override
  protected @Nullable SourceAttributes sources(
      Map<String, String> attributes, @Nullable SourceLocation source) {
    return WebImageCapture.enabled() ? new SourceAttributes(attributes, source) : null;
  }

  @Override
  protected LiveContext context(ExpansionContext context) {
    return new RootContext(context, owner);
  }

  @Override
  protected ViewNode<LiveBehavior> backend(BackendContent content, ExpansionContext context) {
    if (content instanceof LiveTree tree) {
      return lower(tree.node(), context);
    }
    state.report(
        context.location(),
        "document-only-content",
        content.describe() + " works only in a static page",
        "Place it in the page around the browser root, or build it from portable elements.");
    return new ViewNode.Empty<>();
  }

  /// Adds the element's own interaction to the bindings of the [LiveElement] around it. Where both
  /// handle one event, the element's handler runs first.
  @Override
  protected @Nullable LiveBehavior interact(
      TagData element,
      @Nullable LiveBehavior payload,
      Location location,
      ExpansionContext context) {
    var interaction = element.interaction;
    var added =
        payload instanceof LiveBehavior.Bindings bindings ? bindings : LiveBehavior.Bindings.NONE;
    var widget = added.widget() == null ? LiveBehavior.portable(element.behavior) : added.widget();
    if (interaction == Interaction.NONE) {
      if (widget == added.widget() && element.tooltip == null) {
        return payload;
      }
      return new LiveBehavior.Bindings(
          added.events(), added.controls(), widget, element.tooltip != null);
    }
    var events = new LinkedHashMap<EventListener.Key, EventListener>(added.events());
    var controls = added.controls();
    var click = interaction.click();
    if (click != null) {
      var target = owner;
      listen(events, EventListener.of(Events.CLICK, _ -> target.get().update(click), null));
    }
    var value = interaction.value();
    if (value != null) {
      if (controls.value() != null) {
        state.report(
            location,
            "control-value",
            "Two bindings control the same value property",
            "Bind the property on the element or on its live adapter, once.");
      }
      controls = controls.withValue(value.state());
      listen(
          events,
          EventListener.of(
              Events.INPUT,
              event -> {
                var control = event.control();
                if (!control.composing()) {
                  value.edit().accept(control.value());
                }
              },
              null));
    }
    var checked = interaction.checked();
    if (checked != null) {
      if (controls.checked() != null) {
        state.report(
            location,
            "control-checked",
            "Two bindings control the same checked property",
            "Bind the property on the element or on its live adapter, once.");
      }
      controls = controls.withChecked(checked.state());
      listen(
          events,
          EventListener.of(
              Events.CHANGE, event -> checked.edit().accept(event.control().checked()), null));
    }
    return new LiveBehavior.Bindings(events, controls, widget, element.tooltip != null);
  }

  private static void listen(Map<EventListener.Key, EventListener> events, EventListener own) {
    events.merge(own.key(), own, (added, first) -> added.precededBy(first.handler()));
  }

  @Override
  protected ViewNode<LiveBehavior> extension(
      Placement.Extension<LiveContext, LiveBehavior> content, ExpansionContext context) {
    return new LinkedNode.Special<>(((EffectPlacement) content).payload(), false);
  }

  @Override
  protected void expanded(
      ViewNode.Tag<LiveBehavior> node, TagData element, ExpansionContext context) {
    var payload = node.payload();
    if (payload instanceof LiveBehavior.Bindings bindings) {
      LiveBehavior.validate(bindings, node.tag(), node.attributes(), node.location(), state);
    }
  }

  @Override
  protected RuntimeException failureContext(Diagnostic diagnostic) {
    return new ViewException(List.of(diagnostic));
  }

  @Override
  protected Map<String, String> liveDeclarations(Declarations live, Declarations into) {
    return styles.registerLive(live, into);
  }
}
