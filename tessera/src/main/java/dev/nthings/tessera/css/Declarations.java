package dev.nthings.tessera.css;

import dev.nthings.tessera.foundation.FluentBuilder;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.SequencedMap;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;

/// A mutable set of declarations and custom properties, written through the [Styled] methods, plus
/// the conditional styles written with [#on(Condition, StyleBlock)] and
/// [#startingStyle(StyleBlock)]. Elements hold one for their style, and state, selector and scope
/// callbacks receive one to fill. The last call wins: writing a property again replaces its value,
/// and writing a shorthand (such as [#p(CssLength)] or [#border(Border)]) removes the longhands it
/// covers (such as [#pt(CssLength)] or [#borderBlockEnd(Border)]), so a longhand only wins when
/// written after its shorthand.
public final class Declarations implements Styled<Declarations>, FluentBuilder<Declarations> {

  /// The number of [State] constants: states rank first, then group states, then [Media] features.
  private static final int STATE_COUNT = State.values().length;

  private static final String LIGHT_CHOSEN = beneath("html[data-color-scheme=light]");
  private static final String DARK_CHOSEN = beneath("html[data-color-scheme=dark]");
  private static final String LIGHT_NOT_CHOSEN = beneath("html:not([data-color-scheme=light])");

  /// Matches the styled element when it is `root` or lies beneath it, without adding specificity.
  private static String beneath(String root) {
    return "&:where(" + root + "," + root + " *)";
  }

  /// Preserve shorthand-before-longhand order without allocating or scanning every CSS property for
  /// each mark or table cell. Most elements set only a handful.
  private final Map<CssProperty, String> declarations = new TreeMap<>();

  /// Custom properties (with --) and authored properties outside CssProperty, in the order of their
  /// last write, since any of them may be a shorthand of another.
  private final SequencedMap<String, String> namedProperties = new LinkedHashMap<>();

  /// Dark overrides for adaptive custom properties in a nested theme.
  private @Nullable Map<String, String> darkProperties;

  void darkProperty(String name, String value) {
    if (darkProperties == null) {
      darkProperties = new LinkedHashMap<>();
    }
    darkProperties.put(name, value);
  }

  /// Nested rules in emission order: generated boxes, container queries, then states (in [State]
  /// order), then group states (in order of their [State]), then media features (in [Media] order),
  /// then the starting style. Container queries keep the order they were written in, and other
  /// equal ranks first-use order. So a later one wins over an earlier one at equal specificity.
  private final List<Nested> nested = new ArrayList<>(0);

  /// The `@keyframes` rules of the animations written here.
  private final Set<String> keyframes = new LinkedHashSet<>(0);

  /// The themes set here, which the backend checks.
  private final List<Theme> themes = new ArrayList<>(0);

  /// The conditions the enclosing rules already require.
  private final List<Condition> enclosing;

  /// Whether the current `grid-template-columns` are those of a [ContentFrame] or one of its bands.
  private boolean frameColumns;

  /// A conditional rule: the styles that apply while `condition` holds.
  private record Nested(Condition condition, Declarations style) {}

  /// Generated boxes use the same nesting and hashing as conditions. They target a different box,
  /// so they cannot contribute a grid placement for the host.
  enum Generated implements Condition {
    BEFORE("&::before"),
    AFTER("&::after");

    private final String selector;

    Generated(String selector) {
      this.selector = selector;
    }
  }

  /// The condition of a [#startingStyle(StyleBlock)] block.
  enum EntryCondition implements Condition {
    STARTING_STYLE
  }

  /// Creates an empty refinement, for building a style outside an element.
  public Declarations() {
    this(List.of());
  }

  /// An empty refinement inside rules that already require the `enclosing` conditions.
  Declarations(List<Condition> enclosing) {
    this.enclosing = enclosing;
  }

  @Override
  public Declarations styles(StyleBlock block) {
    block.configure(this);
    return this;
  }

  @Override
  public Declarations self() {
    return this;
  }

  /// Every declaration goes through here, so a shorthand removes the longhands it covers.
  Declarations put(CssProperty property, String value) {
    return write(property, value, null);
  }

  private Declarations write(CssProperty property, String value, @Nullable Declarations from) {
    var covered = property.longhands();
    var history = StyleHistory.current();
    if (history != null) {
      history.record(
          this, property.cssName(), value, from, declarations.get(property), covered, declarations);
    }
    covered.forEach(declarations::remove);
    declarations.put(property, value);
    if (property == CssProperty.GRID_TEMPLATE_COLUMNS) {
      frameColumns = false;
    }
    return this;
  }

  Declarations put(CssProperty property, CssValue value) {
    return put(property, value.toCss());
  }

  /// A comma-separated list of values, as `box-shadow` and `transition-property` take.
  Declarations put(CssProperty property, List<? extends CssValue> values) {
    return put(property, CssText.joined(", ", values));
  }

  /// Keeps authored and typed declarations for the same property in the same slot.
  void authored(String property, String value) {
    CssIdent.requirePlain(property);
    AuthoredCss.checkValue(value);
    var name = property.toLowerCase(Locale.ROOT);
    var known = CssProperty.named(name);
    if (known == null) {
      writeNamed(name, value, null);
    } else {
      put(known, value);
    }
  }

  /// Defines `property` on the elements this style applies to, as `--name: value`.
  public Declarations customProperty(CustomProperty property, CssValue value) {
    writeNamed(property.toCss(), value.toCss(), null);
    return this;
  }

  private void writeNamed(String name, String value, @Nullable Declarations from) {
    var history = StyleHistory.current();
    if (history != null) {
      history.record(this, name, value, from, namedProperties.get(name), List.of(), declarations);
    }
    namedProperties.putLast(name, value);
    if (darkProperties != null) {
      darkProperties.remove(name);
    }
  }

  /// Runs `styles` on the values an entry transition starts from, emitted as a nested
  /// `@starting-style` block: when the element first renders or leaves `display: none`, it starts
  /// from these values and transitions to its normal style. Calling again extends the same block.
  public Declarations startingStyle(StyleBlock styles) {
    return on(EntryCondition.STARTING_STYLE, styles);
  }

  /// Writes `other`'s declarations, custom properties and conditional styles into this one as if
  /// their style methods were called here: `other` wins on conflicts, and its shorthands remove
  /// this one's longhands.
  public Declarations mergeFrom(Declarations other) {
    if (other == this) {
      return this;
    }
    other.declarations.forEach((key, value) -> write(key, value, other));
    frameColumns |= other.frameColumns;
    other.namedProperties.forEach((name, value) -> writeNamed(name, value, other));
    if (other.darkProperties != null) {
      other.darkProperties.forEach(this::darkProperty);
    }
    mergeConditionalFrom(other);
    return this;
  }

  /// Writes `other`'s conditional styles, and the keyframes and themes it uses, into this one.
  private void mergeConditionalFrom(Declarations other) {
    other.nested.forEach(rule -> nested(rule.condition()).mergeFrom(rule.style()));
    keyframes.addAll(other.keyframes);
    themes.addAll(other.themes);
  }

  /// The refinement holding the styles for `condition`, created on first use. Container queries can
  /// overlap, so one extends its earlier rule only while no other container query follows it. A
  /// repeated query after another one opens a new rule, which wins over both. A condition an
  /// enclosing rule already requires adds nothing, so this refinement holds those styles itself:
  /// `on(State.HOVER, s -> s.on(State.HOVER, ...))` emits one `&:hover` rule, and a motion-safe
  /// transition inside `on(Media.MOTION_SAFE, ...)` one `@media` block.
  Declarations nested(Condition condition) {
    if ((condition instanceof Generated
            || condition instanceof State
            || condition instanceof StateMatch)
        && enclosing.stream().anyMatch(Generated.class::isInstance)) {
      throw new IllegalArgumentException(
          "Apply states to the host before selecting a single pseudo-element");
    }
    if (enclosing.contains(condition)) {
      return this;
    }
    for (var rule : condition instanceof ContainerQuery ? lastContainerRule() : nested) {
      if (rule.condition().equals(condition)) {
        return rule.style();
      }
    }
    var style = new Declarations(inside(enclosing, condition));
    nested.add(new Nested(condition, style));
    nested.sort(Comparator.comparingInt(rule -> rank(rule.condition())));
    return style;
  }

  /// The container rule written last, or an empty list without one. Only generated boxes precede
  /// the container rules.
  private List<Nested> lastContainerRule() {
    int start = 0;
    while (start < nested.size() && nested.get(start).condition() instanceof Generated) {
      start++;
    }
    int end = start;
    while (end < nested.size() && nested.get(end).condition() instanceof ContainerQuery) {
      end++;
    }
    return nested.subList(Math.max(start, end - 1), end);
  }

  /// The conditions in force inside a rule for `condition` nested in rules requiring `enclosing`.
  static List<Condition> inside(List<Condition> enclosing, Condition condition) {
    var conditions = new ArrayList<Condition>(enclosing.size() + 1);
    conditions.addAll(enclosing);
    conditions.add(condition);
    return conditions;
  }

  /// The emission rank of `condition`: equal ranks keep first-use order.
  private static int rank(Condition condition) {
    return switch (condition) {
      case Generated _ -> -2;
      case ContainerQuery _ -> -1;
      case State state -> state.ordinal();
      case StateMatch match ->
          (match.group() == null ? 0 : STATE_COUNT) + match.states().getLast().ordinal();
      case Media media -> 2 * STATE_COUNT + media.ordinal();
      case EntryCondition _ -> Integer.MAX_VALUE;
    };
  }

  /// The prelude that opens a condition's nested rule.
  static String prelude(Condition condition) {
    return switch (condition) {
      case Generated box -> box.selector;
      case ContainerQuery query -> query.prelude();
      case State state -> state.prelude();
      case StateMatch match -> match.prelude();
      case Media media -> media.prelude();
      case EntryCondition _ -> "@starting-style";
    };
  }

  void register(Keyframes frames) {
    keyframes.add(frames.rule());
  }

  void use(Theme theme) {
    themes.add(theme);
  }

  /// Compiler-facing: sets `view-transition-name` to `name` and, when `transitionClass` is not
  /// null, `view-transition-class`. Authors attach a `TransitionKey` to the element instead; the
  /// compiler passes that key's name and class, which the key has already validated, so they are
  /// emitted as given.
  Declarations viewTransition(String name, @Nullable String transitionClass) {
    put(CssProperty.VIEW_TRANSITION_NAME, name);
    if (transitionClass != null) {
      put(CssProperty.VIEW_TRANSITION_CLASS, transitionClass);
    }
    return this;
  }

  /// Writes the live form of this style into `into` for a live backend: each plain declaration
  /// reads its value from the custom property `--tl-<property>` on the element, so the rule stays
  /// the same however the values change. `values` receives each of those properties with its
  /// current value, plus this style's own custom properties, which are live values as they are;
  /// `generated` receives the names of the `--tl-` properties. Conditional and starting styles are
  /// written as they are.
  void writeLiveShape(Declarations into, Map<String, String> values, Consumer<String> generated) {
    declarations.forEach((property, value) -> {
      if (property == CssProperty.COLOR_SCHEME && value.equals(ColorScheme.LIGHT_DARK.toCss())) {
        // The explicit scheme selectors must travel with the dual-scheme declaration.
        into.put(property, value);
        return;
      }
      var name = "--tl-" + property.cssName();
      into.put(property, "var(" + name + ")");
      values.put(name, value);
      generated.accept(name);
    });
    namedProperties.forEach((property, value) -> {
      // An inline token would outrank its dark rule. Vary the two inputs instead.
      var dark = darkProperties == null ? null : darkProperties.get(property);
      if (dark != null) {
        var lightName = "--tl-light" + property;
        var darkName = "--tl-dark" + property;
        values.put(lightName, value);
        values.put(darkName, dark);
        into.writeNamed(property, "var(" + lightName + ")", null);
        into.darkProperty(property, "var(" + darkName + ")");
      } else if (property.startsWith("--")) {
        values.put(property, value);
      } else {
        var name = "--tl-" + property;
        into.namedProperties.put(property, "var(" + name + ")");
        values.put(name, value);
        generated.accept(name);
      }
    });
    into.mergeConditionalFrom(this);
  }

  /// Compiler-facing: whether an `aspect-ratio` is declared, which reserves an image's layout space
  /// in place of `width` and `height` attributes.
  boolean hasAspectRatio() {
    return declarations.containsKey(CssProperty.ASPECT_RATIO);
  }

  /// Compiler-facing: whether an image with this style stretches to a fixed `aspect-ratio` whatever
  /// the ratio of its file. An `object-fit` other than `fill` crops or fits the file instead, and
  /// `auto` prefers the ratio of the file.
  boolean stretchesToRatio() {
    var ratio = declarations.get(CssProperty.ASPECT_RATIO);
    return ratio != null
        && !ratio.contains("auto")
        && "fill".equals(declarations.getOrDefault(CssProperty.OBJECT_FIT, "fill"));
  }

  /// Compiler-facing: whether this style, in any condition, writes a `::before` or `::after`.
  boolean hasGeneratedBox() {
    return nested.stream()
        .anyMatch(rule -> rule.condition() instanceof Generated || rule.style().hasGeneratedBox());
  }

  /// Marks the `grid-template-columns` just written as those of a [ContentFrame], until another
  /// value replaces them.
  Declarations markFrameColumns() {
    frameColumns = true;
    return this;
  }

  /// Compiler-facing: whether this style, outside its conditional rules, lays out children on the
  /// columns of a [ContentFrame].
  boolean isContentFrame() {
    return frameColumns && "grid".equals(declarations.get(CssProperty.DISPLAY));
  }

  /// Compiler-facing: whether an element with this style takes a grid cell without choosing its
  /// column, so the browser places it in the first free one.
  boolean needsColumn() {
    return takesCell() && !placesColumn();
  }

  private boolean takesCell() {
    var display = declarations.get(CssProperty.DISPLAY);
    var position = declarations.get(CssProperty.POSITION);
    return !("none".equals(display)
        || "contents".equals(display)
        || "absolute".equals(position)
        || "fixed".equals(position));
  }

  /// Whether a column placement is declared here or in a conditional rule.
  boolean placesColumn() {
    return declarations.containsKey(CssProperty.GRID_COLUMN)
        || declarations.containsKey(CssProperty.GRID_COLUMN_START)
        || declarations.containsKey(CssProperty.GRID_COLUMN_END)
        || declarations.containsKey(CssProperty.GRID_AREA)
        || nested.stream()
            .anyMatch(
                rule -> !(rule.condition() instanceof Generated) && rule.style().placesColumn());
  }

  /// Whether an element can skip style collection, including its themes and animation rules.
  boolean isEmpty() {
    return declarations.isEmpty()
        && namedProperties.isEmpty()
        && nested.isEmpty()
        && keyframes.isEmpty()
        && themes.isEmpty()
        && (darkProperties == null || darkProperties.isEmpty());
  }

  /// Writes the plain declarations and custom properties into `sink`.
  private void writeDeclarations(CssSink sink) {
    declarations.forEach((property, value) -> sink.declaration(property.cssName(), value));
    namedProperties.forEach(sink::declaration);
  }

  /// Writes everything this style emits inside its rule into `sink`: the declarations, then the
  /// conditional rules. Reports the keyframes and themes this style and its conditional rules use.
  void writeBody(CssSink sink) {
    if (sink instanceof InspectionSink inspection) {
      inspection.owner(this);
    }
    writeDeclarations(sink);
    // Falling back to the initial transition-property (all) keeps an in-flight transition
    // running. Exclude motion when its media rule goes away. A plain list already does this,
    // and must survive even when it was written separately or merged from another style.
    if (!nested.isEmpty() && !hasTransition()) {
      for (var rule : nested) {
        if (rule.condition() == Media.MOTION_SAFE && rule.style().hasTransition()) {
          sink.declaration(CssProperty.TRANSITION_PROPERTY.cssName(), "none");
          break;
        }
      }
    }
    sink.uses(keyframes, themes);
    writeSchemeRules(sink);
    for (var rule : nested) {
      sink.open(prelude(rule.condition()));
      rule.style().writeBody(sink);
      sink.close();
    }
  }

  private boolean hasTransition() {
    return declarations.containsKey(CssProperty.TRANSITION)
        || declarations.containsKey(CssProperty.TRANSITION_PROPERTY);
  }

  // Keep the specificity of the owning selector. An explicit page choice beats the OS
  // preference, and a locked theme has neither conditional values nor scheme overrides.
  private void writeSchemeRules(CssSink sink) {
    boolean dual =
        ColorScheme.LIGHT_DARK.toCss().equals(declarations.get(CssProperty.COLOR_SCHEME));
    var dark = darkProperties;
    if (!dual && (dark == null || dark.isEmpty())) {
      return;
    }
    if (dual) {
      sink.open(LIGHT_CHOSEN);
      sink.declaration("color-scheme", "light");
      sink.close();
    }
    sink.open(DARK_CHOSEN);
    if (dual) {
      sink.declaration("color-scheme", "dark");
    }
    if (dark != null) {
      dark.forEach(sink::declaration);
    }
    sink.close();
    if (dark != null && !dark.isEmpty()) {
      sink.open("@media (prefers-color-scheme:dark)");
      sink.open(LIGHT_NOT_CHOSEN);
      dark.forEach(sink::declaration);
      sink.close();
      sink.close();
    }
  }

  /// The plain declarations and custom properties as a CSS block body, without braces.
  String toCssBlockBody() {
    var text = new CssSink.Text();
    writeDeclarations(text);
    return text.toString();
  }
}
