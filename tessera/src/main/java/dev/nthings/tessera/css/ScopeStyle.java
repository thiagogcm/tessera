package dev.nthings.tessera.css;

import dev.nthings.tessera.foundation.FluentBuilder;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Function;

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

  private static final String ROOT = ":scope";

  private final Map<String, Declarations> selectorRules = new LinkedHashMap<>();
  private final List<String> stylesheets = new ArrayList<>(0);
  private final List<QueryBlock> queryBlocks = new ArrayList<>(0);

  /// The rules that apply while `query` holds.
  private record QueryBlock(Condition.Query query, ScopeStyle rules) {}

  /// The conditions the enclosing blocks already require.
  private final List<Condition> enclosing;

  /// Whether these are the styles of the whole document instead of an id scope.
  private final boolean document;

  ScopeStyle() {
    this(List.of(), false);
  }

  private ScopeStyle(List<Condition> enclosing, boolean document) {
    this.enclosing = enclosing;
    this.document = document;
  }

  /// The styles of a whole document, whose rules no `@scope` block limits.
  static ScopeStyle document() {
    return new ScopeStyle(List.of(), true);
  }

  /// Throws IllegalStateException inside an id scope, where a selector cannot reach the
  /// pseudo-elements of the document's root.
  void requireDocument() {
    if (!document) {
      throw new IllegalStateException(
          "A view transition belongs to the document: pass it to Compiler.withDocumentStyles");
    }
  }

  @Override
  public ScopeStyle self() {
    return this;
  }

  /// Applies reusable rules in this scope, including inside a query. Repeated selectors extend the
  /// same declarations in call order.
  public ScopeStyle styles(ScopeBlock block) {
    block.configure(this);
    return this;
  }

  /// Adds a [ViewTransition] to the compiler's document styles. Throws IllegalStateException in a
  /// component's scope, whose selectors cannot reach the snapshots.
  public ScopeStyle viewTransition(ViewTransition transition) {
    return styles(transition);
  }

  /// Styles the scope's root element, `:scope`.
  public ScopeStyle root(StyleBlock styles) {
    return select(ROOT, styles);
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
  /// `on(Media.MOTION_SAFE, ...)` or `on(container.atLeast(CssLength.rem(48)), ...)`. Blocks are
  /// emitted after the scope's plain rules, in the order they were written, so a later block wins
  /// where two queries hold at once. Consecutive calls with an equal query share one block. Inside
  /// a block for an equal query, the rules join the enclosing block.
  public ScopeStyle on(Condition.Query query, ScopeBlock rules) {
    rules.configure(enclosing.contains(query) ? this : block(query));
    return this;
  }

  private ScopeStyle block(Condition.Query query) {
    if (queryBlocks.isEmpty() || !queryBlocks.getLast().query().equals(query)) {
      queryBlocks.add(
          new QueryBlock(query, new ScopeStyle(Declarations.inside(enclosing, query), document)));
    }
    return queryBlocks.getLast().rules();
  }

  /// Selects a reusable block for each registered mode, from narrowest to widest. Pass a method
  /// reference such as `recipe::forSize` or a function returning a block.
  public <M extends Enum<M>> ScopeStyle responsive(
      Breakpoints<M> sizes, Function<M, ? extends ScopeBlock> preset) {
    return responsive(sizes, (mode, view) -> view.styles(preset.apply(mode)));
  }

  /// Applies the callback once per registered mode, from narrowest to widest, when authoring CSS.
  /// Each block uses the exclusive query from [Breakpoints#only].
  public <M extends Enum<M>> ScopeStyle responsive(
      Breakpoints<M> sizes, BiConsumer<M, ScopeStyle> rules) {
    sizes.forEachRange((mode, query) -> on(query, nested -> rules.accept(mode, nested)));
    return this;
  }

  /// Compiler-facing: whether these rules give the scope's root a grid column or take it out of the
  /// grid. Only [#root(StyleBlock)] and authored rules count: other selectors are not parsed.
  boolean placesRoot() {
    var root = selectorRules.get(ROOT);
    return (root != null && !root.needsColumn())
        || stylesheets.stream().anyMatch(ScopeStyle::mentionsColumn)
        || queryBlocks.stream().anyMatch(block -> block.rules().placesRoot());
  }

  /// Compiler-facing: whether these rules may give a grid column to elements below the scope's
  /// root. Selectors are not parsed, so a rule for any of them counts.
  boolean placesContent() {
    return selectorRules.entrySet().stream()
            .anyMatch(rule -> !rule.getKey().equals(ROOT) && rule.getValue().placesColumn())
        || stylesheets.stream().anyMatch(ScopeStyle::mentionsColumn)
        || queryBlocks.stream().anyMatch(block -> block.rules().placesContent());
  }

  private static boolean mentionsColumn(String rules) {
    return rules.contains("grid-column") || rules.contains("grid-area");
  }

  /// Writes the rules of the id scope's `@scope` block, without the block, into `sink`.
  void write(CssSink sink) {
    selectorRules.forEach((selector, style) -> {
      sink.open(selector);
      style.writeBody(sink);
      sink.close();
    });
    stylesheets.forEach(sink::rules);
    for (var block : queryBlocks) {
      sink.open(Declarations.prelude(block.query()));
      block.rules().write(sink);
      sink.close();
    }
  }
}
