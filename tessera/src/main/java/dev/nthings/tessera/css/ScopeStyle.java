package dev.nthings.tessera.css;

import dev.nthings.tessera.foundation.FluentBuilder;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;

/// The styles of one id scope: the `@scope` block around a [dev.nthings.tessera.core.Scope]'s root,
/// in `@layer components`. Authors receive it in
/// [dev.nthings.tessera.core.Scope#configureScope(ScopeStyle)] and fill it; they do not construct
/// it. Selectors stop at nested scopes, so an outer scope's rules don't reach inside a nested one.
///
/// Each rule's [Declarations] can also hold conditional styles ([Styled#on(Condition, StyleBlock)])
/// and a starting style ([Declarations#startingStyle(StyleBlock)]), which nest inside that rule.
/// [#on(Condition.Query, ScopeBlock)] groups whole rules under a media feature or a container
/// query.
public final class ScopeStyle implements FluentBuilder<ScopeStyle> {

  private final Map<String, Declarations> selectorRules = new LinkedHashMap<>();
  private final List<String> stylesheets = new ArrayList<>(0);
  private final Map<Condition.Query, ScopeStyle> queryBlocks = new LinkedHashMap<>();

  /// The conditions the enclosing blocks already require.
  private final List<Condition> enclosing;

  ScopeStyle() {
    this(List.of());
  }

  private ScopeStyle(List<Condition> enclosing) {
    this.enclosing = enclosing;
  }

  @Override
  public ScopeStyle self() {
    return this;
  }

  /// Styles the scope's root element, `:scope`.
  public ScopeStyle root(StyleBlock styles) {
    return select(":scope", styles);
  }

  /// Styles the elements matching `selector` inside the id scope. The selector is a raw CSS
  /// selector list: it is not validated and is emitted as written, so use `:scope` to refer to the
  /// scope root. Calling again with the same selector extends the same rule.
  public ScopeStyle select(String selector, StyleBlock styles) {
    styles.configure(selectorRules.computeIfAbsent(selector, _ -> new Declarations(enclosing)));
    return this;
  }

  /// Appends complete rules from trusted author code within this scope, after typed selectors and
  /// before grouped queries. For example, `stylesheet(":scope img { mask-mode: alpha }")`. The text
  /// is checked for unbalanced delimiters but emitted verbatim. Never interpolate user input.
  public ScopeStyle stylesheet(String rules) {
    if (!rules.isBlank()) {
      AuthoredCss.checkRules(rules);
      stylesheets.add(rules);
    }
    return this;
  }

  /// Wraps the rules `rules` writes in an `@media` or `@container` block for `query`, such as
  /// `on(Media.MOTION_SAFE, ...)` or `on(container.atLeast(CssLength.rem(48)), ...)`. Calling again
  /// with an equal query extends the same block. Blocks are emitted after the scope's plain rules,
  /// in first-use order. Inside a block for an equal query, the rules join the enclosing block.
  public ScopeStyle on(Condition.Query query, ScopeBlock rules) {
    rules.configure(
        enclosing.contains(query)
            ? this
            : queryBlocks.computeIfAbsent(
                query, _ -> new ScopeStyle(Declarations.inside(enclosing, query))));
    return this;
  }

  /// Applies the callback once per registered mode, from narrowest to widest, when authoring CSS.
  /// Each block uses the exclusive query from [Breakpoints#only].
  public <M extends Enum<M>> ScopeStyle responsive(
      Breakpoints<M> sizes, BiConsumer<M, ScopeStyle> rules) {
    for (var mode : sizes.modes()) {
      on(sizes.only(mode), nested -> rules.accept(mode, nested));
    }
    return this;
  }

  /// Writes the rules of the id scope's `@scope` block, without the block, into `sink`.
  void write(CssSink sink) {
    selectorRules.forEach((selector, style) -> {
      sink.open(selector);
      style.writeBody(sink);
      sink.close();
    });
    stylesheets.forEach(sink::rules);
    queryBlocks.forEach((query, block) -> {
      sink.open(Declarations.prelude(query));
      block.write(sink);
      sink.close();
    });
  }
}
