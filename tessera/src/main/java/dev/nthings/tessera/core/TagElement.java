package dev.nthings.tessera.core;

import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.Declarations;
import dev.nthings.tessera.css.Group;
import dev.nthings.tessera.css.PositionArea;
import dev.nthings.tessera.css.PositionTry;
import dev.nthings.tessera.css.StyleBlock;
import dev.nthings.tessera.css.Styled;
import dev.nthings.tessera.css.TransitionKey;
import dev.nthings.tessera.diagnostic.SourceLocation;
import dev.nthings.tessera.foundation.FluentBuilder;
import dev.nthings.tessera.internal.authoring.TagData;
import dev.nthings.tessera.internal.diagnostic.SourceProvenance;
import dev.nthings.tessera.internal.foundation.Decimals;
import dev.nthings.tessera.internal.foundation.Identifiers;
import java.util.List;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;

/// HTML element node backed by a [TagName] and a [Declarations]. Authors usually create one through
/// the [Elements] factories.
///
/// Besides the [Styled] methods and the child methods of [ParentElement], an element takes:
///
/// - Attributes: [#attr], [#boolAttr], [#removeAttr], and typed shortcuts such as [#title],
///   [#tabIndex], [#popover] and [#dimensions].
/// - References to other elements, resolved to their DOM ids: [#idRef], [#labelFor], [#list],
///   [#href(ElementRef)] and [#command].
/// - Accessibility: [#role(Role)] and one typed method per `aria-*` attribute, such as [#ariaLabel]
///   or [#ariaExpanded]. The generic attribute methods refuse `id`, `role` and `aria-*`, so these
///   go through the typed methods, and the compiler checks the result against the [Role]
///   requirements.
///
/// Give the element an id with [#id(ElementRef)]. Features that need the element's own id
/// ([#ref()], [#tooltip], [#anchor()]) bind an anonymous ref when none is bound; a named ref bound
/// before or after them gives the element its id, and every ref names the same element. Two named
/// refs asking for different ids report `conflicting-element-id`.
///
/// An element renders the same in a page and in a browser root. Continuously changing styles
/// ([#live(StyleBlock)]) compile to ordinary declarations in a document and to one stable rule in a
/// browser root. A built-in widget's bundled behavior (such as tabs) is loaded by document output
/// only.
///
/// [#onClick(Runnable)], [#bindValue(String, Consumer)] and [#bindChecked(boolean, Consumer)] make
/// an element interactive in a browser root. The browser module's `LiveElement` handles any other
/// event. A page reports an interactive element as `live-outside-root`, except in the fallback of a
/// mount, which shows it before it works.
public final class TagElement
    implements Element,
        TagHost,
        Styled<TagElement>,
        ParentElement<TagElement>,
        FluentBuilder<TagElement> {

  final TagData data;

  TagElement(TagName tag) {
    this(tag, SourceProvenance.capture());
  }

  private TagElement(TagName tag, @Nullable SourceLocation source) {
    data = new TagData(tag, source);
  }

  /// Copies this builder, so a component can wire the copy without writing the builder the caller
  /// still holds. The children are the same objects, as are the [ElementRef] handles: a ref is an
  /// identity, not configuration. The tooltip and live styles are copies.
  public TagElement copy() {
    var source = data.source;
    return copy(
        source == null ? null : SourceProvenance.placedAt(source, SourceProvenance.capture()));
  }

  private TagElement copy(@Nullable SourceLocation location) {
    var copy = new TagElement(data.tag, location);
    copy.data.style.mergeFrom(data.style);
    copy.data.attributes.putAll(data.attributes);
    copy.data.idReferences.putAll(data.idReferences);
    copy.data.children.addAll(data.children);
    copy.data.refs.addAll(data.refs);
    copy.data.groups.addAll(data.groups);
    var liveStyle = data.live;
    if (liveStyle != null) {
      copy.data.live = new Declarations().mergeFrom(liveStyle);
    }
    copy.data.tooltip = data.tooltip == null ? null : data.tooltip.copy();
    copy.data.anchorSelf = data.anchorSelf;
    copy.data.anchorTarget = data.anchorTarget;
    copy.data.transitionKey = data.transitionKey;
    copy.data.navigationHeading = data.navigationHeading;
    copy.data.unknownDimensions = data.unknownDimensions;
    copy.data.behavior = data.behavior;
    copy.data.initial = data.initial;
    copy.data.interaction = data.interaction;
    return copy;
  }

  @Override
  public TagElement styles(StyleBlock block) {
    block.configure(data.style);
    return this;
  }

  @Override
  public TagElement self() {
    return this;
  }

  /// Capture a host for binding without replacing an explicit application placement.
  @Override
  public TagElement toTagElement() {
    var source = data.source;
    return copy(
        source == null ? null : SourceProvenance.inContext(source, SourceProvenance.capture()));
  }

  // --- Attributes -------------------------------------------------------------------------------

  /// Sets an arbitrary attribute. An HTML element stores the name in lowercase, since HTML names
  /// are case-insensitive; SVG names keep their case, except those of URL attributes such as
  /// `href`. The name must start with an ASCII letter, `_` or `:` and contain only ASCII letters,
  /// digits, `-`, `_`, `.` and `:`, or IllegalArgumentException is thrown. `id`
  /// ([#id(ElementRef)]), `role` and `aria-*` have typed methods and are refused here with
  /// IllegalArgumentException. So are the attributes that embed script or markup, inline event
  /// handlers (`on*`) and `srcdoc`: a portable element runs no script of its own, and expansion
  /// reports a `javascript:` URL as `script-url`.
  public TagElement attr(String name, String value) {
    return set(Attributes.generic(data.tag, name), value);
  }

  /// Sets the initial value and native form-reset default of an input other than file, a textarea,
  /// or a single select. A select uses the first option with the matching value, or the browser's
  /// default selection if none matches. Use [#initialSelectedValues(List)] for a multiple select.
  /// Leave the corresponding generic attributes and textarea children unset. A retained control
  /// keeps its original default across browser renders; to initialize it again, change its key.
  public TagElement initialValue(String value) {
    data.initial = data.initial.withValue(value);
    return this;
  }

  /// Sets the initial checked state and native form-reset default of a checkbox or radio input.
  /// Leave the generic `checked` attribute unset.
  public TagElement initialChecked(boolean checked) {
    data.initial = data.initial.withChecked(checked);
    return this;
  }

  /// Sets the multiple select’s reset defaults. Pass no values for an empty selection.
  public TagElement initialSelectedValues(String... values) {
    return initialSelectedValues(List.of(values));
  }

  /// Sets the initial selection and native form-reset default of a multiple select. Each matching
  /// option starts selected. Leave the options' generic `selected` attributes unset.
  public TagElement initialSelectedValues(List<String> values) {
    data.initial = data.initial.withSelectedValues(values);
    return this;
  }

  /// Runs `action` when the user clicks this element in a browser root, or activates a button with
  /// the keyboard, and then renders the root again. The action runs within the click's user
  /// activation, so it may open a dialog. Calling `onClick` again replaces the action.
  ///
  /// In the static fallback of a mount, a `<button>` with an action is disabled until the root
  /// starts.
  public TagElement onClick(Runnable action) {
    data.interaction = data.interaction.withClick(action);
    return this;
  }

  /// Binds an input, textarea or single select to application state in a browser root. The control
  /// shows `value`. Each edit goes to `edit`, and the root renders again, so an edit that does not
  /// change the bound state is reverted. While an input method composes text, `edit` waits for the
  /// final text.
  ///
  /// In the static fallback of a mount, `value` is the initial value.
  public TagElement bindValue(String value, Consumer<String> edit) {
    data.interaction = data.interaction.withValue(value, edit);
    return this;
  }

  /// Binds a checkbox or radio input to application state in a browser root, as [#bindValue(String,
  /// Consumer)] does for text.
  public TagElement bindChecked(boolean checked, Consumer<Boolean> edit) {
    data.interaction = data.interaction.withChecked(checked, edit);
    return this;
  }

  /// Sets a boolean attribute such as `disabled` or `open`: present with an empty value. Use
  /// `onlyIf(condition, el -> el.boolAttr(name))` to set it conditionally. Refuses `id`, `role` and
  /// `aria-*` as [#attr(String, String)] does.
  public TagElement boolAttr(String name) {
    return attr(name, "");
  }

  /// Removes the attribute `name`, including one set through [#idRef], so it is not emitted. Does
  /// nothing if it is not set. Refuses `id`, `role` and `aria-*` as [#attr(String, String)] does.
  public TagElement removeAttr(String name) {
    name = Attributes.generic(data.tag, name);
    data.attributes.remove(name);
    data.idReferences.remove(name);
    return this;
  }

  /// Sets `attribute` to the DOM ids of `targets` once they are bound on the page. Throws
  /// IllegalArgumentException if no target is given, for a name [#attr(String, String)] refuses, or
  /// for a URL-valued attribute such as `href` or `src`; link to an element with
  /// [#href(ElementRef)].
  public TagElement idRef(String attribute, ElementRef... targets) {
    return reference(Attributes.idList(data.tag, attribute), targets);
  }

  /// Sets `for` to the DOM id of `control`, on a `<label>`.
  public TagElement labelFor(ElementRef control) {
    return reference("for", control);
  }

  /// Sets `list` to the DOM id of a `<datalist>` that offers suggestions for this input.
  public TagElement list(ElementRef datalist) {
    return reference("list", datalist);
  }

  /// Same-page fragment link: `href="#<target dom id>"`.
  public TagElement href(ElementRef target) {
    return reference("href", target);
  }

  /// SVG paint reference: `fill="url(#<paint dom id>)"`.
  public TagElement fill(ElementRef paint) {
    return reference("fill", paint);
  }

  /// SVG stroke paint reference: `stroke="url(#<paint dom id>)"`.
  public TagElement stroke(ElementRef paint) {
    return reference("stroke", paint);
  }

  /// SVG markers at the beginning of a path.
  public TagElement markerStart(ElementRef marker) {
    return reference("marker-start", marker);
  }

  /// SVG markers at interior vertices.
  public TagElement markerMid(ElementRef marker) {
    return reference("marker-mid", marker);
  }

  /// SVG markers at the end of a path, such as an arrowhead.
  public TagElement markerEnd(ElementRef marker) {
    return reference("marker-end", marker);
  }

  /// SVG clip-path reference: `clip-path="url(#<clip dom id>)"`.
  public TagElement clipPath(ElementRef clip) {
    return reference("clip-path", clip);
  }

  /// SVG mask reference: `mask="url(#<mask dom id>)"`.
  public TagElement mask(ElementRef mask) {
    return reference("mask", mask);
  }

  /// SVG filter reference: `filter="url(#<filter dom id>)"`.
  public TagElement filter(ElementRef filter) {
    return reference("filter", filter);
  }

  /// Sets `commandfor` and `command`, so activating this element runs `command` on the element
  /// bound to `target`, plus any payload attributes of a custom command. `show-modal`, `close` and
  /// `request-close` need a `<dialog>` target, and `toggle-popover`, `show-popover` and
  /// `hide-popover` need a target with a `popover` attribute; otherwise the compiler reports
  /// `incompatible-command-target`. Custom commands accept any target. Use `element.ref()` to
  /// target an element you hold.
  public TagElement command(ElementRef target, Command command) {
    reference("commandfor", target).set("command", command.wireValue());
    command.payload().forEach(this::attr);
    return this;
  }

  /// Sets the `popover` attribute to `mode`.
  public TagElement popover(PopoverMode mode) {
    return set("popover", Identifiers.fromConstant(mode.name()));
  }

  /// Sets `closedby` on a `<dialog>`, choosing which user actions close it. See [ClosedBy].
  public TagElement closedBy(ClosedBy closedBy) {
    return set("closedby", closedBy.wireValue());
  }

  /// Sets the `width` and `height` attributes, in CSS pixels.
  public TagElement dimensions(int width, int height) {
    return set("width", Integer.toString(width)).set("height", Integer.toString(height));
  }

  /// Opts an `<img>` out of the `image-dimensions` check when its intrinsic dimensions are unknown
  /// at authoring time, such as for external or user-supplied URLs. Prefer [#dimensions(int, int)]
  /// or a CSS `aspect-ratio` whenever the dimensions or ratio are known, to prevent layout shift.
  /// Throws IllegalStateException if this element is not an `<img>`.
  public TagElement unknownDimensions() {
    if (data.tag != HtmlTag.IMG) {
      throw new IllegalStateException(
          "unknownDimensions() is only valid on <img> elements, not <" + data.tag.tagName() + ">");
    }
    data.unknownDimensions = true;
    return this;
  }

  public TagElement title(String title) {
    return set("title", title);
  }

  /// Sets `tabindex`. A positive value is reported as `tabindex-positive`; use `0` or `-1`.
  public TagElement tabIndex(int index) {
    return set("tabindex", Integer.toString(index));
  }

  // --- Accessibility ----------------------------------------------------------------------------

  /// Sets `role`. The compiler checks the required name, children and attributes of the role.
  public TagElement role(Role role) {
    return set("role", role.wireValue());
  }

  /// Sets `aria-label`, the accessible name as text.
  public TagElement ariaLabel(String label) {
    return set("aria-label", label);
  }

  /// Sets `aria-labelledby` to the bound `labels`, which name the element. Throws
  /// IllegalArgumentException with no targets.
  public TagElement ariaLabelledBy(ElementRef... labels) {
    return reference("aria-labelledby", labels);
  }

  /// Sets `aria-describedby` to the bound `descriptions`. Throws IllegalArgumentException with no
  /// targets.
  public TagElement ariaDescribedBy(ElementRef... descriptions) {
    return reference("aria-describedby", descriptions);
  }

  public TagElement ariaErrorMessage(ElementRef message) {
    return reference("aria-errormessage", message);
  }

  /// Sets `aria-controls` to the bound `controlled` elements, e.g. a tab's panel. Throws
  /// IllegalArgumentException with no targets.
  public TagElement ariaControls(ElementRef... controlled) {
    return reference("aria-controls", controlled);
  }

  public TagElement ariaHidden(boolean hidden) {
    return set("aria-hidden", Boolean.toString(hidden));
  }

  public TagElement ariaCurrent(AriaCurrent current) {
    return set("aria-current", Identifiers.fromConstant(current.name()));
  }

  public TagElement ariaExpanded(boolean expanded) {
    return set("aria-expanded", Boolean.toString(expanded));
  }

  public TagElement ariaChecked(AriaChecked checked) {
    return set("aria-checked", Identifiers.fromConstant(checked.name()));
  }

  /// Marks the row or column header by which a table is sorted. Set on the active header only.
  public TagElement ariaSort(AriaSort sort) {
    return set("aria-sort", Identifiers.fromConstant(sort.name()));
  }

  public TagElement ariaSelected(boolean selected) {
    return set("aria-selected", Boolean.toString(selected));
  }

  public TagElement ariaPressed(boolean pressed) {
    return set("aria-pressed", Boolean.toString(pressed));
  }

  public TagElement ariaBusy(boolean busy) {
    return set("aria-busy", Boolean.toString(busy));
  }

  public TagElement ariaDisabled(boolean disabled) {
    return set("aria-disabled", Boolean.toString(disabled));
  }

  public TagElement ariaInvalid(boolean invalid) {
    return set("aria-invalid", Boolean.toString(invalid));
  }

  public TagElement ariaRequired(boolean required) {
    return set("aria-required", Boolean.toString(required));
  }

  public TagElement ariaModal(boolean modal) {
    return set("aria-modal", Boolean.toString(modal));
  }

  public TagElement ariaLive(AriaLive live) {
    return set("aria-live", Identifiers.fromConstant(live.name()));
  }

  public TagElement ariaHasPopup(AriaPopup popup) {
    return set("aria-haspopup", Identifiers.fromConstant(popup.name()));
  }

  /// Sets `aria-level`, the level of a `role="heading"`. Throws IllegalArgumentException outside 1
  /// through 6.
  public TagElement ariaLevel(int level) {
    if (level < 1 || level > 6) {
      throw new IllegalArgumentException("aria-level must be 1 to 6: " + level);
    }
    return set("aria-level", Integer.toString(level));
  }

  /// Sets `aria-keyshortcuts`, the keys that activate the element, e.g. `Alt+K`.
  public TagElement ariaKeyShortcuts(String shortcuts) {
    return set("aria-keyshortcuts", shortcuts);
  }

  public TagElement ariaValueNow(double value) {
    return set("aria-valuenow", Decimals.format(value));
  }

  /// A human-readable value for a range, such as elapsed time with units.
  public TagElement ariaValueText(String value) {
    return set("aria-valuetext", value);
  }

  public TagElement ariaValueMin(double value) {
    return set("aria-valuemin", Decimals.format(value));
  }

  public TagElement ariaValueMax(double value) {
    return set("aria-valuemax", Decimals.format(value));
  }

  /// Sets an attribute whose name the library chose, so it needs no check.
  TagElement set(String name, String value) {
    data.attributes.put(name, value);
    data.idReferences.remove(name);
    return this;
  }

  private TagElement reference(String attribute, ElementRef... targets) {
    if (targets.length == 0) {
      throw new IllegalArgumentException(attribute + " requires at least one target");
    }
    // Reserve the slot so resolved ids keep declaration order.
    data.attributes.putIfAbsent(attribute, "");
    data.idReferences.put(attribute, List.of(targets));
    return this;
  }

  /// Appends `child`. Throws IllegalStateException if this is a void element, which cannot have
  /// children.
  @Override
  public TagElement child(Content child) {
    var node = child.intoElement();
    data.requireChildren();
    data.children.add(node);
    return this;
  }

  /// Binds `elementRef` to this element, so its DOM id is resolved on the page and other elements
  /// can reference it. An element may carry several refs: they all resolve to one DOM id, taken
  /// from the named ref ([ElementRef#scoped] or [ElementRef#page]) if there is one, otherwise
  /// generated as `<tag>-<n>`. Two named refs asking for different ids report
  /// `conflicting-element-id`. Binding the same ref twice on one element has no further effect.
  public TagElement id(ElementRef elementRef) {
    // ElementRef keeps identity equality, so contains matches the same handle only.
    if (!data.refs.contains(elementRef)) {
      data.refs.add(elementRef);
    }
    return this;
  }

  /// Returns a ref to this element: the first one bound, or a new anonymous ref bound now. Pass it
  /// to `command`, `labelFor`, `aria*` or `href` on other elements.
  public ElementRef ref() {
    if (data.refs.isEmpty()) {
      data.refs.add(ElementRef.anonymous());
    }
    return data.refs.getFirst();
  }

  /// Adds a tooltip that describes this element, shown while it is hovered or focused; Escape hides
  /// it. HTML has no such behavior, so a static document loads the `tessera-tooltip` page script,
  /// and a browser root runs its own Java counterpart. The tooltip is emitted right after this
  /// element, which `aria-describedby` links to it, and positioned above it, with flip fallbacks.
  /// `tooltip` configures the tooltip element, a `<span>` with `popover="hint"` and
  /// `role="tooltip"`: its text, children and styles. Both elements get a DOM id: an anonymous ref
  /// is bound to either one that has none.
  public TagElement tooltip(ElementBlock tooltip) {
    // A live adapter needs an id on the trigger, so static fallback content takes the same one.
    ref();
    var base =
        Elements.span()
            .set("popover", "hint")
            .role(Role.TOOLTIP)
            .positionArea(PositionArea.of(PositionArea.Part.BLOCK_START))
            .positionTryFallbacks(
                PositionTry.flip(PositionTry.Flip.BLOCK), PositionTry.flip(PositionTry.Flip.INLINE))
            .m(CssLength.rem(0.25));
    tooltip.configure(base);
    // The popover source must be an HTMLElement. A standalone SVG can still be a CSS anchor.
    if (data.tag instanceof SvgTag && base.data.anchorTarget == null) {
      base.data.anchorTarget = anchor().ref();
    }
    base.ref();
    data.tooltip = base;
    return this;
  }

  /// Declares an anchor named after this element's DOM id, so [#anchoredTo] elements can position
  /// against it. Binds an anonymous ref when this element has none.
  public TagElement anchor() {
    ref();
    data.anchorSelf = true;
    return this;
  }

  /// Positions this element against `anchor`, with `area` and the given fallbacks. The anchor must
  /// call [#anchor()] and be laid out earlier on the page. Otherwise the position names nothing,
  /// and no error is reported. An unbound `anchor` is reported as `unbound-reference`.
  public TagElement anchoredTo(
      ElementRef anchor, PositionArea area, PositionTry firstFallback, PositionTry... fallbacks) {
    data.anchorTarget = anchor;
    return positionArea(area).positionTryFallbacks(firstFallback, fallbacks);
  }

  /// Marks this element as part of `group`, so descendants can style themselves by its state with
  /// `on(group.state(State.HOVER), ...)`. Adds the class `g-<name>`; marking again with an equal
  /// group changes nothing. See [Group].
  public TagElement group(Group group) {
    if (!data.groups.contains(group)) {
      data.groups.add(group);
    }
    return this;
  }

  /// Emits `view-transition-name` (and class) for a cross-document transition. Keys are checked per
  /// page (`duplicate-transition-key`) and across the site (`unshared-transition-key`). See
  /// [TransitionKey].
  public TagElement transitionKey(TransitionKey key) {
    data.transitionKey = key;
    return this;
  }

  /// Writes styles that change continuously, such as an animated size or a progress width, through
  /// `styles`. A live backend compiles them into one rule that reads each value from a custom
  /// property on this element, so new values add no style rules; static compilation emits them as
  /// ordinary declarations. Calling again extends the same live styles. Only plain declarations are
  /// live: write state and media rules with `on(...)`.
  public TagElement live(StyleBlock styles) {
    var target = data.live;
    if (target == null) {
      target = new Declarations();
      data.live = target;
    }
    styles.configure(target);
    return this;
  }
}
