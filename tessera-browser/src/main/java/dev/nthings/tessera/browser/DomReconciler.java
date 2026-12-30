package dev.nthings.tessera.browser;

import dev.nthings.tessera.core.HtmlTag;
import dev.nthings.tessera.internal.engine.ControlSemantics;
import dev.nthings.tessera.internal.engine.LinkedNode;
import dev.nthings.tessera.internal.live.ViewSnapshot;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Predicate;
import org.graalvm.webimage.api.JSObject;
import org.jspecify.annotations.Nullable;

/// Retains native elements and anchored logical groups within one owned host.
///
/// A render turn runs these phases in order. [#commit] patches the DOM from the committed tree to
/// the candidate, which becomes the committed tree, and only detaches what it replaces; the first
/// commit builds off the host and then replaces the fallback content. [#retire] releases the
/// resources of replaced subtrees with their application cleanups, [#updateWidgets] applies the
/// widget bindings, [#handOff] moves focus and the reading position from a replaced fallback, and
/// [#activate] starts the effects the commit placed. No application cleanup or effect runs while
/// the DOM is being patched. A root that closes or fails during a phase releases everything through
/// [#close] once its turn ends.
final class DomReconciler {
  /// Identity of every unkeyed text node; keyed groups are [KeyedGroup]s, kinds are tag names and
  /// group definitions.
  private static final Object TEXT = new Object();

  /// Identity of every effect. `Live.effect` places each effect alone in a keyed group, so the
  /// group's key restarts it.
  private static final Object EFFECT = new Object();

  /// A keyed group matches only a previous group with the same key and definition.
  private record KeyedGroup(String key, Object definition) {}

  private final JSObject host;
  private final BrowserRoot root;
  private List<Mounted> roots = List.of();

  /// Obsolete subtrees the active commit detached; released with their cleanups by [#retire].
  private final List<Mounted> retiring = new ArrayList<>();

  /// Effects the active commit placed; started by [#activate].
  private final List<Mounted> starting = new ArrayList<>();

  /// The elements of the latest commit that have or had a widget.
  private List<Mounted> widgets = List.of();

  /// Controls whose native state the active commit sets once every sibling is in place.
  private final List<ControlUpdate> controlUpdates = new ArrayList<>();

  /// `retained` is the native state to restore for the properties that bindings leave to the
  /// browser, or `null` to apply only the bindings.
  private record ControlUpdate(Mounted instance, @Nullable JSObject retained) {}

  private boolean mounted;

  /// The fallback content the first commit replaced, until [#handOff].
  private @Nullable JSObject fallback;

  DomReconciler(JSObject host, BrowserRoot root) {
    this.host = host;
    this.root = root;
  }

  boolean mounted() {
    return mounted;
  }

  /// Patches the DOM to `snapshot` and makes it the committed tree. The first commit builds off the
  /// host and replaces the fallback content in one step; if that installation fails, the original
  /// fallback nodes return, with their native state and focus. A failure of a later commit leaves
  /// the DOM inconsistent, so the caller closes the root.
  void commit(ViewSnapshot<LiveBehavior> snapshot) {
    for (var instance : widgets) {
      var controller = instance.widget;
      if (controller != null) {
        controller.beforePatch();
      }
    }
    widgets = new ArrayList<>();
    if (mounted) {
      roots = reconcile(host, roots, snapshot.roots(), null);
      finishControls();
      return;
    }
    var staging = Dom.element("div");
    roots = reconcile(staging, List.of(), snapshot.roots(), null);
    var replaced = Dom.takeFallback(host);
    try {
      Dom.replaceChildren(host, staging);
      finishControls();
      mounted = true;
    } finally {
      if (!mounted) {
        Dom.restoreFallback(host, replaced);
      }
    }
    fallback = replaced;
  }

  /// Releases the obsolete subtrees the last commit replaced, descendant first, running their
  /// application cleanups, and reports the cleanups that failed.
  void retire() {
    var failures = new ArrayList<RuntimeException>();
    retiring.forEach(instance -> release(instance, failures));
    retiring.clear();
    report("Effect cleanup failed", failures);
  }

  /// Creates and updates the widget controllers, once the tree and references are committed.
  void updateWidgets() {
    for (var instance : widgets) {
      // A widget can fire events whose handler closes the root.
      if (root.closed()) {
        return;
      }
      var binding = LiveBehavior.widget((LinkedNode.Tag<LiveBehavior>) instance.view);
      var controller = instance.widget;
      if (binding != null) {
        if (controller == null) {
          controller = binding.create(instance.first, root);
          instance.widget = controller;
        }
        controller.update(binding);
      } else if (controller != null) {
        instance.widget = null;
        controller.close();
      }
    }
  }

  /// Completes the first commit's handoff from the fallback content, once references and widgets
  /// are in place and before effects start. Focus events it fires reach the committed handlers.
  void handOff() {
    var replaced = fallback;
    fallback = null;
    if (replaced != null) {
      Dom.handOff(host, replaced);
    }
  }

  /// Starts the effects the last commit placed, in document order, while the root remains open. A
  /// start that closes the root stops the batch: no later effect starts. Start failures are
  /// collected and reported without closing the root.
  void activate() {
    var failures = new ArrayList<RuntimeException>();
    for (var instance : starting) {
      if (root.closed()) {
        break;
      }
      var placement = (LinkedNode.Special<LiveBehavior>) instance.view;
      var effect = ((LiveBehavior.Reaction) placement.payload()).effect();
      var services = new BrowserServices(root);
      try {
        effect.start(services);
        instance.effect = services;
      } catch (RuntimeException failure) {
        failures.add(failure);
        services.dispose(failures);
      }
    }
    starting.clear();
    report("Effect failed to start", failures);
  }

  /// Reports `failures`, if any.
  private void report(String what, List<RuntimeException> failures) {
    Failures.reportAll(Failures.inRoot(what, root.hostId()), failures);
  }

  /// Releases every listener and effect, closes open dialogs and popovers, then empties the owned
  /// host. Application cleanup failures are collected for one report. Clearing the host rather than
  /// removing retained ranges also disposes a tree left inconsistent by a failed commit, whose new
  /// nodes hold nothing but listeners.
  void close(List<RuntimeException> failures) {
    roots.forEach(instance -> release(instance, failures));
    roots = List.of();
    retiring.forEach(instance -> release(instance, failures));
    retiring.clear();
    starting.clear();
    controlUpdates.clear();
    widgets = List.of();
    fallback = null;
    if (mounted) {
      Dom.closeTransient(host);
      Dom.clear(host);
    }
  }

  /// Releases the resources of `instance` and its descendants, innermost first, without touching
  /// the DOM. Each instance releases once, although a failed commit can leave one reachable twice.
  private static void release(Mounted instance, List<RuntimeException> failures) {
    if (instance.released) {
      return;
    }
    instance.released = true;
    instance.children.forEach(child -> release(child, failures));
    var effect = instance.effect;
    if (effect != null) {
      effect.dispose(failures);
    }
    var widget = instance.widget;
    if (widget != null) {
      Failures.attempt(failures, widget::close);
    }
    instance.events.values().forEach(binding -> Dom.release(binding.cleanup));
    instance.formListeners.forEach(Dom::release);
  }

  /// Plans the change from `previous` to `next` with [SiblingPlan], then moves only the retained
  /// ranges outside the longest run already in order, creates new nodes in their final position,
  /// and detaches the rest for [#retire]. Matched nodes are patched in sibling order with
  /// creations, so effects start in document order.
  private List<Mounted> reconcile(
      JSObject parent,
      List<Mounted> previous,
      List<LinkedNode<LiveBehavior>> next,
      @Nullable JSObject end) {
    if (sameOrder(previous, next)) {
      // A cursor move can change values and handlers without moving any row. Keep the mounted
      // list and patch in document order, including controls, widgets and effects.
      for (int i = 0; i < next.size(); i++) {
        patch(parent, previous.get(i), next.get(i));
      }
      return previous;
    }
    if (previous.isEmpty()) {
      var created = new ArrayList<Mounted>(next.size());
      for (var child : next) {
        created.add(create(parent, child, end));
      }
      return created;
    }
    var plan =
        SiblingPlan.of(previous, instance -> instance.identity, next, DomReconciler::identity);
    // Backwards, so each retained range moves before an anchor already in its final place.
    for (var index = next.size() - 1; index >= 0; index--) {
      if (plan.moves(index)) {
        var old = previous.get(plan.match(index));
        Dom.moveRange(parent, old.first, old.last, anchor(previous, plan.anchor(index), end));
      }
    }
    var result = new ArrayList<Mounted>(next.size());
    for (var index = 0; index < next.size(); index++) {
      var slot = plan.match(index);
      if (slot != SiblingPlan.NEW) {
        var old = previous.get(slot);
        patch(parent, old, next.get(index));
        result.add(old);
      } else {
        var before = anchor(previous, plan.anchor(index), end);
        result.add(create(parent, next.get(index), before));
      }
    }
    for (var slot = 0; slot < previous.size(); slot++) {
      if (!plan.retains(slot)) {
        var obsolete = previous.get(slot);
        Dom.removeRange(obsolete.first, obsolete.last);
        retiring.add(obsolete);
      }
    }
    return result;
  }

  /// Equal positions match even for repeated unkeyed tags: each takes the earliest unused sibling
  /// of its kind. Check the entire list before patching, so a mismatch needs no rollback.
  private static boolean sameOrder(List<Mounted> previous, List<LinkedNode<LiveBehavior>> next) {
    if (previous.size() != next.size()) {
      return false;
    }
    for (int i = 0; i < next.size(); i++) {
      if (!previous.get(i).identity.equals(identity(next.get(i)))) {
        return false;
      }
    }
    return true;
  }

  /// The first node of previous sibling `slot`, or `end` for [SiblingPlan#END].
  private static @Nullable JSObject anchor(
      List<Mounted> previous, int slot, @Nullable JSObject end) {
    return slot == SiblingPlan.END ? end : previous.get(slot).first;
  }

  /// What a child matches among its previous siblings: a keyed child its key, an unkeyed child the
  /// earliest unmatched sibling of its kind (tag name, text, effect or group definition), so a
  /// conditional sibling of another kind does not shift the match. Equal identities are always
  /// compatible, so a matched node is patched and an unmatched one replaced.
  private static Object identity(LinkedNode<LiveBehavior> node) {
    return switch (node) {
      case LinkedNode.Group<LiveBehavior> group -> {
        var key = group.key();
        yield key != null ? new KeyedGroup(key, group.definition()) : group.definition();
      }
      case LinkedNode.Special<LiveBehavior> _ -> EFFECT;
      case LinkedNode.Tag<LiveBehavior> tag -> tag.tag();
      case LinkedNode.Text<LiveBehavior> _ -> TEXT;
    };
  }

  /// Creates the nodes of `view` before `before`. A new option writes its declared `selected`
  /// default even inside a retained select, so options that arrive in a later render apply the
  /// select's initial value; a choice the user already made is restored after the patch.
  private Mounted create(
      JSObject parent, LinkedNode<LiveBehavior> view, @Nullable JSObject before) {
    return switch (view) {
      case LinkedNode.Text(var text) -> {
        var node = Dom.text(text);
        Dom.insert(parent, node, before);
        yield new Mounted(view, node, node);
      }
      case LinkedNode.Tag<LiveBehavior> tag -> {
        var node = Dom.element(tag.tag().namespace().uri(), tag.tag().tagName());
        var instance = new Mounted(view, node, node);
        attributes(node, Map.of(), tag.attributes(), LinkedNode.Defaults.NONE);
        liveProperties(node, Map.of(), tag.liveProperties());
        formListeners(instance, tag);
        events(instance, LiveBehavior.bindings(tag).events());
        instance.children = reconcile(node, List.of(), tag.children(), null);
        Dom.insert(parent, node, before);
        if (LiveBehavior.widget(tag) != null) {
          widgets.add(instance);
        }
        queueControl(instance, tag, fallbackState(node, tag));
        yield instance;
      }
      case LinkedNode.Group<LiveBehavior> group -> {
        var first = Dom.marker();
        var last = Dom.marker();
        Dom.insert(parent, first, before);
        Dom.insert(parent, last, before);
        var instance = new Mounted(view, first, last);
        instance.children = reconcile(parent, List.of(), group.children(), last);
        yield instance;
      }
      case LinkedNode.Special<LiveBehavior> _ -> {
        var anchor = Dom.marker();
        Dom.insert(parent, anchor, before);
        var instance = new Mounted(view, anchor, anchor);
        starting.add(instance);
        yield instance;
      }
    };
  }

  private void patch(JSObject parent, Mounted instance, LinkedNode<LiveBehavior> next) {
    switch (next) {
      case LinkedNode.Text(var text) -> {
        if (!((LinkedNode.Text<LiveBehavior>) instance.view).content().equals(text)) {
          Dom.textValue(instance.first, text);
        }
      }
      case LinkedNode.Tag<LiveBehavior> tag -> patchTag(instance, tag);
      case LinkedNode.Group<LiveBehavior> group ->
          instance.children = reconcile(parent, instance.children, group.children(), instance.last);
      case LinkedNode.Special<LiveBehavior> _ -> {}
    }
    instance.view = next;
  }

  private void patchTag(Mounted instance, LinkedNode.Tag<LiveBehavior> tag) {
    var previous = (LinkedNode.Tag<LiveBehavior>) instance.view;
    var defaults = instance.keepDefaults(tag.defaults());
    var node = instance.first;
    if (LiveBehavior.widget(tag) != null || instance.widget != null) {
      widgets.add(instance);
    }
    if (isFormControl(tag)) {
      // Read before the patch can change it.
      queueControl(
          instance, tag, keepsState(previous, tag, defaults) ? Dom.captureControl(node) : null);
    }
    if (!previous.attributes().isEmpty() || !tag.attributes().isEmpty()) {
      attributes(node, previous.attributes(), tag.attributes(), defaults);
    }
    if (!previous.liveProperties().isEmpty() || !tag.liveProperties().isEmpty()) {
      liveProperties(node, previous.liveProperties(), tag.liveProperties());
    }
    events(instance, LiveBehavior.bindings(tag).events());
    // The children of a textarea with a typed default are its reset baseline, which stays in place.
    if (!defaults.text()) {
      instance.children = reconcile(node, instance.children, tag.children(), null);
    }
  }

  /// Whether a retained control must get its native state back after the patch: a binding hands a
  /// property back to the browser, or the options of a browser-owned select with a typed default
  /// may change.
  private static boolean keepsState(
      LinkedNode.Tag<LiveBehavior> previous,
      LinkedNode.Tag<LiveBehavior> tag,
      LinkedNode.Defaults defaults) {
    var old = LiveBehavior.bindings(previous).controls();
    var next = LiveBehavior.bindings(tag).controls();
    if (tag.tag() == HtmlTag.SELECT) {
      return !next.isControlled() && (defaults.selection() || old.isControlled());
    }
    return (old.value() != null && next.value() == null)
        || (old.checked() != null && next.checked() == null);
  }

  /// What the user changed on the fallback control that the created control `node` replaces, or
  /// `null`. On the first commit, a fallback control with the same id stands in for the previous
  /// instance, so the user's edits carry over as on a retained control.
  private @Nullable JSObject fallbackState(JSObject node, LinkedNode.Tag<LiveBehavior> tag) {
    var id = tag.attributes().get("id");
    if (mounted || id == null || !isFormControl(tag)) {
      return null;
    }
    var control = Dom.find(host, id);
    return control == null ? null : Dom.captureFallbackControl(control, node);
  }

  private static boolean isFormControl(LinkedNode.Tag<LiveBehavior> tag) {
    return tag.tag() == HtmlTag.INPUT
        || tag.tag() == HtmlTag.TEXTAREA
        || tag.tag() == HtmlTag.SELECT;
  }

  private void queueControl(
      Mounted instance, LinkedNode.Tag<LiveBehavior> tag, @Nullable JSObject retained) {
    if (retained != null || LiveBehavior.bindings(tag).controls().isControlled()) {
      controlUpdates.add(new ControlUpdate(instance, retained));
    }
  }

  /// Restores browser-owned state, then applies bindings, once connected siblings (including the
  /// radios of a group) are in their final positions. A bound property shows application state, so
  /// only the properties without a binding are restored.
  private void finishControls() {
    for (var update : controlUpdates) {
      var retained = update.retained();
      if (retained != null) {
        var tag = (LinkedNode.Tag<LiveBehavior>) update.instance().view;
        var controls = LiveBehavior.bindings(tag).controls();
        Dom.restoreControl(
            update.instance().first,
            retained,
            controls.value() == null
                && ControlSemantics.hasEditableValue(tag.tag(), tag.attributes()),
            controls.checked() == null
                && ControlSemantics.isCheckable(tag.tag(), tag.attributes()));
      }
    }
    for (var update : controlUpdates) {
      applyBindings(update.instance());
    }
    controlUpdates.clear();
  }

  /// Listens for what the user changes on a form control. After an edit, a control with a bound
  /// property requests a render: the application may have accepted the edit, and a bound property
  /// it left unchanged reverts the control. Text controls also track IME composition, so a bound
  /// value waits for it to end. Browsers dispatch a composition's last `input` event while it is
  /// still composing, so an application that waits for the end would never see the committed text:
  /// one more `input` event follows the end.
  private void formListeners(Mounted instance, LinkedNode.Tag<LiveBehavior> tag) {
    if (!isFormControl(tag)) {
      return;
    }
    var node = instance.first;
    var listeners = new ArrayList<JSObject>(3);
    listeners.add(
        Dom.listen(
            node,
            "input",
            _ -> {
              if (bindings(instance).isControlled()) {
                root.invalidate();
              }
            }));
    if (tag.tag() != HtmlTag.SELECT) {
      listeners.add(Dom.listen(node, "compositionstart", _ -> instance.composing = true));
      listeners.add(
          Dom.listen(
              node,
              "compositionend",
              _ -> {
                instance.composing = false;
                Dom.dispatchInput(node);
              }));
    }
    instance.formListeners = List.copyOf(listeners);
  }

  private static ControlProperties bindings(Mounted instance) {
    return LiveBehavior.bindings((LinkedNode.Tag<LiveBehavior>) instance.view).controls();
  }

  private static void applyBindings(Mounted instance) {
    var node = instance.first;
    var controls = bindings(instance);
    var value = controls.value();
    if (value != null && !instance.composing) {
      Dom.value(node, value);
    }
    var checked = controls.checked();
    if (checked != null) {
      Dom.checked(node, checked);
    }
    var selectedValues = controls.selectedValues();
    if (selectedValues != null) {
      Dom.selectValues(node, ControlCodec.values(selectedValues));
    }
  }

  /// Writes changed attributes, except those a typed default of the retained element supplied: they
  /// are its reset baseline.
  private static void attributes(
      JSObject node,
      Map<String, String> previous,
      Map<String, String> next,
      LinkedNode.Defaults defaults) {
    diff(
        node,
        previous,
        next,
        Dom::removeAttribute,
        Dom::attribute,
        name ->
            !(defaults.value() && "value".equals(name))
                && !(defaults.checked() && "checked".equals(name))
                && !(defaults.selection() && "selected".equals(name)));
  }

  /// Sets changed live custom properties through CSSOM, which a `style-src` policy without
  /// `'unsafe-inline'` allows, and removes those no longer declared.
  private static void liveProperties(
      JSObject node, Map<String, String> previous, Map<String, String> next) {
    diff(node, previous, next, Dom::removeStyleProperty, Dom::setStyleProperty, _ -> true);
  }

  private static void diff(
      JSObject node,
      Map<String, String> previous,
      Map<String, String> next,
      BiConsumer<JSObject, String> remove,
      NamedSetter set,
      Predicate<String> canWrite) {
    for (var name : previous.keySet()) {
      if (!next.containsKey(name) && canWrite.test(name)) {
        remove.accept(node, name);
      }
    }
    next.forEach((name, value) -> {
      if (!value.equals(previous.get(name)) && canWrite.test(name)) {
        set.apply(node, name, value);
      }
    });
  }

  @FunctionalInterface
  private interface NamedSetter {
    void apply(JSObject node, String name, String value);
  }

  /// Keeps one native listener per type and phase. A re-render with the same options only swaps the
  /// Java handler it calls, so the previous callback is no longer referenced; different options
  /// register a new listener. A dispatched `once` listener stays spent while it remains bound and
  /// is re-armed only after a render removes it.
  private void events(Mounted instance, Map<EventListener.Key, EventListener> next) {
    if (instance.events.isEmpty() && next.isEmpty()) {
      return;
    }
    var iterator = instance.events.entrySet().iterator();
    while (iterator.hasNext()) {
      var event = iterator.next();
      var listener = next.get(event.getKey());
      if (listener == null || !listener.options().equals(event.getValue().options)) {
        Dom.release(event.getValue().cleanup);
        iterator.remove();
      }
    }
    if (instance.events.isEmpty() && !next.isEmpty()) {
      instance.events = new LinkedHashMap<>();
    }
    next.forEach((key, listener) -> {
      var binding = instance.events.get(key);
      if (binding != null) {
        binding.handler = listener.handler();
      } else {
        instance.events.put(key, new Binding(instance, listener, root));
      }
    });
  }

  private static final class Mounted {
    private LinkedNode<LiveBehavior> view;

    /// Fixed for the node's life: a node is only patched with a view of the same identity.
    private final Object identity;

    private final JSObject first;
    private final JSObject last;
    private List<Mounted> children = List.of();
    private LinkedNode.Defaults defaults;

    /// Allocated on first use: most nodes bind no listeners.
    private Map<EventListener.Key, Binding> events = Map.of();

    private List<JSObject> formListeners = List.of();
    private boolean composing;

    /// The services of a started effect.
    private @Nullable BrowserServices effect;

    private @Nullable WidgetController widget;

    /// Set when this instance's resources are released, so each releases once.
    private boolean released;

    private Mounted(LinkedNode<LiveBehavior> view, JSObject first, JSObject last) {
      this.view = view;
      this.identity = identity(view);
      this.first = first;
      this.last = last;
      this.defaults =
          view instanceof LinkedNode.Tag<LiveBehavior> tag
              ? tag.defaults()
              : LinkedNode.Defaults.NONE;
    }

    /// A typed declaration introduced on a retained control also leaves its DOM baseline in place.
    private LinkedNode.Defaults keepDefaults(LinkedNode.Defaults next) {
      if (next == LinkedNode.Defaults.NONE || next.equals(defaults)) {
        return defaults;
      }
      defaults =
          new LinkedNode.Defaults(
              defaults.value() || next.value(),
              defaults.checked() || next.checked(),
              defaults.text() || next.text(),
              defaults.selection() || next.selection());
      return defaults;
    }
  }

  private static final class Binding {
    private Consumer<NativeEvent> handler;
    private final Set<EventOption> options;
    private final JSObject cleanup;

    private Binding(Mounted target, EventListener listener, BrowserRoot root) {
      this.handler = listener.handler();
      this.options = listener.options();
      var type = listener.type();
      var tag = ((LinkedNode.Tag<LiveBehavior>) target.view).tag();
      this.cleanup =
          Dom.listen(
              target.first,
              type,
              options.contains(EventOption.CAPTURE),
              options.contains(EventOption.PASSIVE),
              options.contains(EventOption.ONCE),
              event ->
                  root.run(
                      "Java '" + type + "' handler",
                      () -> handler.accept(new NativeEvent(event, target.first, tag))));
    }
  }
}
