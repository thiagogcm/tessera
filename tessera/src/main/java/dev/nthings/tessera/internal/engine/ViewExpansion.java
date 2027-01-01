package dev.nthings.tessera.internal.engine;

import dev.nthings.tessera.core.Content;
import dev.nthings.tessera.core.Element;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.FragmentElement;
import dev.nthings.tessera.core.HtmlTag;
import dev.nthings.tessera.core.MathTag;
import dev.nthings.tessera.core.ScopeDefinition;
import dev.nthings.tessera.core.SvgTag;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.core.TagName;
import dev.nthings.tessera.core.ViewContext;
import dev.nthings.tessera.css.Anchor;
import dev.nthings.tessera.css.Declarations;
import dev.nthings.tessera.css.Theme;
import dev.nthings.tessera.diagnostic.Diagnostic;
import dev.nthings.tessera.diagnostic.Location;
import dev.nthings.tessera.diagnostic.SourceLocation;
import dev.nthings.tessera.internal.authoring.AuthoringAccess;
import dev.nthings.tessera.internal.authoring.BackendContent;
import dev.nthings.tessera.internal.authoring.ClassNames;
import dev.nthings.tessera.internal.authoring.Interaction;
import dev.nthings.tessera.internal.authoring.PortableNode;
import dev.nthings.tessera.internal.authoring.SharedStyles;
import dev.nthings.tessera.internal.authoring.TagData;
import dev.nthings.tessera.internal.css.CssAccess;
import dev.nthings.tessera.internal.css.StyleSheet;
import dev.nthings.tessera.internal.diagnostic.SourceAttributes;
import dev.nthings.tessera.internal.diagnostic.SourceProvenance;
import dev.nthings.tessera.internal.foundation.Fnv1a64;
import dev.nthings.tessera.internal.foundation.Identifiers;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/// Shared expansion for one page or one live render. It expands authored content, establishes
/// component and ID scopes, collects styles, and links the result. Each backend lowers its own
/// placements using the same operations.
public abstract class ViewExpansion<C extends ViewContext, M> {

  protected final ViewState state = new ViewState();
  protected final ExpansionContext root;
  protected final StyleSheet styles;

  /// The images whose styles stretch them to a fixed ratio, by identity.
  private final Set<ViewNode.Tag<M>> stretchedImages =
      Collections.newSetFromMap(new IdentityHashMap<>());

  /// HTML parsers stop nesting at 512 open elements and flatten what is deeper. The limit also
  /// stops content that includes itself before it fills the stack.
  private static final int MAX_DEPTH = 512;

  /// How many contents hold the one being expanded, across elements, components and fragments.
  private int depth;

  /// Whether content passed [#MAX_DEPTH]. The rest of the expansion is then left out, since content
  /// that includes itself twice would otherwise reach the limit once per branch.
  private boolean tooDeep;

  /// The failing themes already reported.
  private final Set<Theme> failingThemes = new HashSet<>();

  protected ViewExpansion(StyleSheet styles, ViewScope scope) {
    this.styles = styles;
    this.root =
        new ExpansionContext(
            scope, state, Location.ROOT, null, TagName.Namespace.HTML, null, false);
  }

  /// Only the static compiler and instrumented live images install a metadata writer.
  protected abstract @Nullable SourceAttributes sources(
      Map<String, String> attributes, @Nullable SourceLocation source);

  /// The context that callbacks of this backend's family receive.
  protected abstract C context(ExpansionContext context);

  /// Lowers a placement only this backend knows.
  protected abstract ViewNode<M> extension(
      Placement.Extension<C, M> content, ExpansionContext context);

  /// Checks the `node` that `element` expanded to and collects what it contributes to the backend.
  protected abstract void expanded(ViewNode.Tag<M> node, TagData element, ExpansionContext context);

  /// Lowers content of either backend. Content of the other one is reported and left out.
  protected abstract ViewNode<M> backend(BackendContent content, ExpansionContext context);

  /// The payload of an element that carries behavior and, from its own placement, `payload`.
  protected abstract @Nullable M interact(
      TagData element, @Nullable M payload, Location location, ExpansionContext context);

  /// Whether interactive elements show their initial state without running.
  protected boolean still() {
    return false;
  }

  protected final ViewNode<M> lower(Placement<C, M> content, ExpansionContext context) {
    return switch (content) {
      case Placement.Host<C, M> host -> host(host, context);
      case Placement.OfComponent<C, M>(var type, var source, var expand) ->
          component(type, source, context, child -> expandWith("Expand", expand, child));
      case Placement.OfScope<C, M>(var scope, var source, var expand) ->
          scope(
              scope,
              source,
              context,
              child -> host(callback(child, "Expand", () -> expand.apply(context(child))), child));
      case Placement.Extension<C, M> extension -> extension(extension, context);
    };
  }

  /// Runs an authoring callback of the backend and expands what it returns.
  protected final ViewNode<M> expandWith(
      String phase, Function<C, ? extends Content> content, ExpansionContext context) {
    return expand(
        callback(context, phase, () -> content.apply(context(context)).intoElement()), context);
  }

  private ViewNode.Tag<M> host(Placement.Host<C, M> host, ExpansionContext context) {
    return tag(host.host(), _ -> List.of(), host.payload(), context);
  }

  protected final ViewNode<M> expand(Element node, ExpansionContext context) {
    if (tooDeep) {
      return new ViewNode.Empty<>();
    }
    if (depth == MAX_DEPTH) {
      tooDeep = true;
      reportDepth(context.location());
      return new ViewNode.Empty<>();
    }
    depth++;
    try {
      return expandNested(node, context);
    } finally {
      depth--;
    }
  }

  /// Reports content below `location`, naming only the ends of a component path that may hold
  /// hundreds of entries.
  private void reportDepth(Location location) {
    var path = location.components();
    if (path.size() > 6) {
      path =
          Stream.of(path.subList(0, 3), List.of("..."), path.subList(path.size() - 2, path.size()))
              .flatMap(List::stream)
              .toList();
    }
    state.report(
        new Location(null, null, path, location.tag(), null, location.source()),
        "nesting-depth",
        "Content is nested more than " + MAX_DEPTH + " levels deep",
        "Check for a component that places itself without an end, or flatten the content.");
  }

  private ViewNode<M> expandNested(Element node, ExpansionContext context) {
    return switch (node) {
      case FragmentElement fragment ->
          ViewNode.fragment(
              context.location(),
              children(AuthoringAccess.get().fragment(fragment), context, this::expand));
      case TagElement tag -> tag(tag, context);
      default ->
          switch (AuthoringAccess.get().portable(node)) {
            case PortableNode.Empty _ -> new ViewNode.Empty<>();
            case PortableNode.Text(var text) -> {
              ViewValidation.checkFrameText(text, context.frame(), state);
              yield new LinkedNode.Text<>(text);
            }
            case PortableNode.BackendPlacement(var content) -> backend(content, context);
            case PortableNode.Keyed(var key, var content) ->
                keyed(key, context, child -> expand(content, child));
            case PortableNode.ScopePlacement(var scope, var source) ->
                scope(
                    scope,
                    source,
                    context,
                    child -> tag(callback(child, "Expand", () -> scope.expand(child)), child));
            case PortableNode.ComponentPlacement(var component, var type, var source) ->
                component(
                    type,
                    source,
                    context,
                    child ->
                        expand(
                            callback(child, "Expand", () -> component.expand(child).intoElement()),
                            child));
          };
    };
  }

  /// Expands a component of the authoring class `type` with `body`, in the component's own context.
  private ViewNode<M> component(
      Class<?> type,
      @Nullable SourceLocation source,
      ExpansionContext context,
      Function<ExpansionContext, ViewNode<M>> body) {
    var child = context.withComponent(ClassNames.componentName(type), source);
    return new ViewNode.Group<>(null, type, child.location(), List.of(body.apply(child)));
  }

  protected abstract RuntimeException failureContext(Diagnostic diagnostic);

  /// Compiles the values of this element's live declarations for this backend.
  protected abstract Map<String, String> liveDeclarations(Declarations live, Declarations into);

  /// Opens the id scope of `scope`, registers its styles and marks the explicit host that `host`
  /// expands in the scope's context with `data-scope` and `data-scope-id`.
  private ViewNode<M> scope(
      ScopeDefinition scope,
      @Nullable SourceLocation source,
      ExpansionContext context,
      Function<ExpansionContext, ViewNode.Tag<M>> host) {
    var name = scope.scopeName();
    var unstableDefault = name.isEmpty() && ClassNames.isUnstable(scope.getClass());
    if (unstableDefault) {
      name = "scope";
    }
    var explicit = scope.scopeId();
    var scoped =
        context.withIdScope(
            explicit != null
                ? Identifiers.sanitizeLocalId(explicit)
                : state.nextId(name, context.idScope()),
            explicit == null);
    var scopeId = scoped.idScope().domId();
    var child = scoped.withComponent(name + "[" + scopeId + "]", source);
    if (unstableDefault) {
      state.report(
          child.location(),
          "unstable-scope-name",
          "Scope "
              + scope.getClass().getName()
              + " is an anonymous class or lambda, so its default scopeName() changes between"
              + " builds",
          "Implement the scope as a named class or record, or override scopeName().");
    }
    var registered =
        styles.registerScope(
            name,
            scope instanceof SharedStyles styled ? styled.sharedStyles() : null,
            child.location(),
            block ->
                callback(
                    child,
                    "Style",
                    () -> {
                      scope.configureScope(block);
                      return block;
                    }),
            themesAt(child.location()));
    var hosted = child.withScopedColumns(registered.placesContent());
    var tag = host.apply(registered.placesRoot() ? hosted.withFrame(null) : hosted);
    tag.attributes().put("data-scope", registered.key());
    tag.attributes().put("data-scope-id", scopeId);
    return new ViewNode.Group<>(null, name, child.location(), List.of(tag));
  }

  /// Expands keyed `content` in an id scope of its own, named after its key and the nearest
  /// enclosing element with a named ref. The key is written as hexadecimal UTF-16, so distinct keys
  /// always give distinct scopes.
  private ViewNode<M> keyed(
      String key, ExpansionContext context, Function<ExpansionContext, ViewNode<M>> expand) {
    var child =
        context
            .withIdScope(keyPrefix(context.keyOwner()) + encodeKey(key), false)
            .withComponent("[key=" + key + "]", null);
    var content = expand.apply(child);
    var group =
        content instanceof ViewNode.Group<M> unkeyed && unkeyed.key() == null
            ? unkeyed.withKey(key)
            : new ViewNode.Group<>(
                key, PortableNode.Keyed.class, child.location(), List.of(content));
    if (context.idScope().generated()) {
      state.report(
          group.location(),
          "generated-scope-id",
          "Keyed content is inside scope '"
              + context.idScope().domId()
              + "', whose id was generated",
          "Set scopeId() on each enclosing scope. A generated id is numbered in encounter"
              + " order, so moving a sibling scope renames every keyed id inside it.");
    }
    return group;
  }

  /// The start of the id scopes keyed under `owner`. An owner that sanitizing changes adds its
  /// hash, so page names that differ only in replaced characters keep their keyed content apart.
  private static String keyPrefix(@Nullable String owner) {
    if (owner == null) {
      return "key-";
    }
    var prefix = owner + "-key-";
    var sanitized = Identifiers.sanitizeLocalId(prefix);
    return sanitized.equals(prefix) ? prefix : sanitized + hash(owner) + "-";
  }

  private static String hash(String text) {
    return Fnv1a64.toBase36Hash(Fnv1a64.updateChars(Fnv1a64.OFFSET_BASIS, text));
  }

  /// The UTF-16 units of `key` as four hexadecimal digits each.
  private static String encodeKey(String key) {
    var hex = HexFormat.of();
    var encoded = new StringBuilder(key.length() * 4);
    for (var index = 0; index < key.length(); index++) {
      var unit = key.charAt(index);
      hex.toHexDigits(encoded, (byte) (unit >>> 8));
      hex.toHexDigits(encoded, (byte) unit);
    }
    return encoded.toString();
  }

  /// Runs an authoring callback; a failure keeps its type and gains the component path as a
  /// suppressed diagnostic from the backend.
  private <T> T callback(ExpansionContext context, String phase, Supplier<T> work) {
    try {
      // An importer can emit a component (e.g. Markdown headings) whose tags are created later.
      // Bind the position while it builds them, keeping prebuilt children independent.
      var source = context.location().source();
      return source != null && source.contentOrigin() != null
          ? SourceProvenance.with(() -> source, work)
          : work.get();
    } catch (RuntimeException failure) {
      failure.addSuppressed(
          failureContext(
              Diagnostic.error(
                  "callback-failure",
                  phase + " callback failed: " + failure.getMessage(),
                  "Correct the callback before expanding again.",
                  context.location(),
                  null)));
      throw failure;
    }
  }

  /// Lays out `nodes` in order, dropping those that emit nothing.
  private <N> List<ViewNode<M>> children(
      List<N> nodes,
      ExpansionContext context,
      BiFunction<N, ExpansionContext, ViewNode<M>> expand) {
    var result = new ArrayList<ViewNode<M>>(nodes.size());
    for (var element : nodes) {
      var node = expand.apply(element, context);
      if (!(node instanceof ViewNode.Empty<M>)) {
        result.add(node);
      }
    }
    return result;
  }

  private ViewNode.Tag<M> tag(TagElement host, ExpansionContext context) {
    return tag(host, _ -> List.of(), null, context);
  }

  /// Expands a portable host, then any additional children its backend contributes.
  protected final ViewNode.Tag<M> tag(
      TagElement host,
      Function<ExpansionContext, List<ViewNode<M>>> extra,
      @Nullable M placed,
      ExpansionContext context) {
    var element = AuthoringAccess.get().tag(host);
    var tagName = element.tag;
    var attrs = new LinkedHashMap<String, String>();
    var behavior = element.behavior;
    if (behavior != null) {
      // The host is the custom element its bundled script defines, defined or not.
      var replacement = behavior.element();
      if (replacement != null) {
        tagName = replacement;
      }
      var is = behavior.is();
      if (is != null) {
        attrs.put("is", is);
      }
    }
    attrs.putAll(element.attributes);
    var placedBy = context.location();
    var source =
        element.source != null
            ? SourceProvenance.inContext(element.source, placedBy.source())
            : context.fallbackSource();
    var location = new Location(null, null, placedBy.components(), tagName.tagName(), null, source);
    String domId = null;
    var refs = element.refs();
    if (!refs.isEmpty()) {
      location = state.bind(refs, context.idScope(), location);
      domId = Objects.requireNonNull(location.domId());
      attrs.put("id", domId);
    }
    validateNamespace(tagName, context.namespace(), location);

    var payload = placed;
    var initial = element.initial;
    var interaction = element.interaction;
    if (interaction != Interaction.NONE || element.behavior != null || element.tooltip != null) {
      payload = interact(element, placed, location, context);
      if (still() && interaction != Interaction.NONE) {
        initial = interaction.initial(initial);
        if (interaction.click() != null && tagName == HtmlTag.BUTTON) {
          attrs.put("disabled", "");
        }
      }
    }

    var style = identityStyles(element, domId, location);
    Map<String, String> live = Map.of();
    var liveStyle = element.live;
    if (liveStyle != null) {
      if (style == element.style) {
        style = new Declarations().mergeFrom(style);
      }
      live = liveDeclarations(liveStyle, style);
    }

    var transition = element.transitionKey;
    if (transition != null) {
      state.registerTransition(transition, location);
      var transitionClass = transition.transitionClass();
      if (transitionClass != null) {
        styles.registerTransitionClass(transitionClass);
      }
    }

    var classes =
        styles.registerElement(style, location, themesAt(location), sources(attrs, source));
    if (!element.groups.isEmpty()) {
      var names = new ArrayList<String>();
      element.groups.forEach(group -> names.add(group.className()));
      if (classes != null) {
        names.add(classes);
      }
      classes = String.join(" ", names);
    }
    if (classes != null) {
      var existing = attrs.get("class");
      attrs.put("class", ViewValidation.isNonBlank(existing) ? existing + " " + classes : classes);
    }

    // The builder keeps its own maps live, so the node takes copies.
    var tooltip = element.tooltip;
    Map<String, List<ElementRef>> references =
        element.idReferences.isEmpty() && tooltip == null
            ? Map.of()
            : new LinkedHashMap<>(element.idReferences);
    ViewNode.Tag<M> companion = null;
    if (tooltip != null) {
      companion = tag(tooltip, context);
      attrs.put("data-tessera-tooltip", Objects.requireNonNull(companion.attributes().get("id")));
      references.merge(
          "aria-describedby",
          List.of(tooltip.ref()),
          (authored, added) -> Stream.concat(authored.stream(), added.stream()).toList());
    }

    var owner = keyOwner(refs);
    var childContext =
        (owner == null ? context : context.withKeyOwner(owner))
            .withNamespace(tagName.contentNamespace())
            .withFrame(
                !context.scopedColumns() && CssAccess.get().isContentFrame(element.style)
                    ? location
                    : null);
    var children = children(element.children, childContext, this::expand);
    var additional = extra.apply(childContext);
    if (!additional.isEmpty()) {
      children.addAll(additional);
    }
    var node =
        new ViewNode.Tag<>(
            tagName, location, payload, attrs, references, children, live, initial, companion);
    if (context.frame() != null) {
      ViewValidation.checkFrameChild(node, style, state);
    }
    if (tagName == HtmlTag.IMG) {
      ViewValidation.checkImage(node, style, element.unknownDimensions, state);
      if (CssAccess.get().stretchesToRatio(style)) {
        stretchedImages.add(node);
      }
    } else if (tagName == HtmlTag.PICTURE) {
      ViewValidation.checkPicture(node, stretchedImages, state);
    }
    expanded(node, element, context);
    return node;
  }

  /// Reports the contrast failures of each theme set at `location`, once per theme.
  private Consumer<Theme> themesAt(Location location) {
    return theme -> {
      var failures = theme.contrastFailures();
      if (!failures.isEmpty() && failingThemes.add(theme)) {
        failures.forEach(
            failure -> state.report(location, failure.rule(), failure.message(), failure.fix()));
      }
    };
  }

  private void validateNamespace(TagName tag, TagName.Namespace parent, Location location) {
    if (tag.namespace() == parent
        || (parent == TagName.Namespace.HTML && (tag == SvgTag.SVG || tag == MathTag.MATH))) {
      return;
    }
    if (parent == TagName.Namespace.SVG) {
      state.report(
          location,
          "svg-namespace",
          "<" + tag.tagName() + "> is placed inside SVG content",
          "Place HTML and MathML elements outside the svg element.");
    } else if (parent == TagName.Namespace.MATHML) {
      state.report(
          location,
          "math-namespace",
          "<" + tag.tagName() + "> is placed inside MathML content",
          "Place it in an element that holds text, such as <mtext>, or outside the math element.");
    } else if (tag instanceof MathTag) {
      state.report(
          location,
          "math-namespace",
          "MathML <" + tag.tagName() + "> is placed outside a math element",
          "Place it inside el(MathTag.MATH), and not inside an element that holds text, such as"
              + " <mi>.");
    } else {
      state.report(
          location,
          "svg-namespace",
          "SVG <" + tag.tagName() + "> is placed outside an svg element",
          "Place SVG shapes inside an <svg> root, such as Icon.svg(...) or Icon.stroked(...).");
    }
  }

  private Declarations identityStyles(TagData element, @Nullable String domId, Location location) {
    var anchor = element.anchorTarget;
    var transition = element.transitionKey;
    if (!element.anchorSelf && anchor == null && transition == null) {
      return element.style;
    }
    var style = new Declarations().mergeFrom(element.style);
    if (domId != null && element.anchorSelf) {
      style.anchorName(anchorIdent(domId));
    }
    if (anchor != null) {
      var target =
          state.boundId(
              anchor,
              () -> "<" + element.tag.tagName() + "> anchoredTo (anchor must be laid out earlier)",
              location);
      if (target != null) {
        style.positionAnchor(anchorIdent(target));
      }
    }
    if (transition != null) {
      CssAccess.get().viewTransition(style, transition.name(), transition.transitionClass());
    }
    return style;
  }

  private static Anchor anchorIdent(String domId) {
    var sanitized = Identifiers.sanitize(domId);
    if (sanitized.equals(domId)) {
      return Anchor.named("anchor-" + domId);
    }
    return Anchor.named("anchor-" + sanitized + "-" + hash(domId));
  }

  /// The first named ref of an element, which names the id scopes of the keyed content below it.
  private static @Nullable String keyOwner(List<ElementRef> refs) {
    for (var ref : refs) {
      var name = AuthoringAccess.get().reference(ref).name();
      if (name != null) {
        return name;
      }
    }
    return null;
  }

  /// A self-contained root has no document head or late contributions to collect before linking.
  protected final List<LinkedNode<M>> expandRoot(Function<C, ? extends Content> content) {
    var nodes = link(expandWith("Expand", content, root));
    ViewValidation.check(nodes, state);
    return nodes;
  }

  /// Resolves references, late slots and tooltip companions of `node` into linked nodes.
  protected final List<LinkedNode<M>> link(ViewNode<M> node) {
    return new ReferenceLinker<M>(state).link(node);
  }

  /// The identities, transitions and diagnostics collected so far.
  public final ViewState state() {
    return state;
  }
}
