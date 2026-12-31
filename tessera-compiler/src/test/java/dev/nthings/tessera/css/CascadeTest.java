package dev.nthings.tessera.css;

import static dev.nthings.tessera.core.Elements.a;
import static dev.nthings.tessera.core.Elements.button;
import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.core.Elements.nav;
import static dev.nthings.tessera.core.Elements.p;
import static dev.nthings.tessera.core.Elements.section;
import static dev.nthings.tessera.support.HtmlAssertions.assertThat;
import static dev.nthings.tessera.support.HtmlAssertions.assertThatIllegalArgumentException;
import static dev.nthings.tessera.support.HtmlAssertions.assertThatIllegalStateException;
import static dev.nthings.tessera.support.RenderedPage.renderMain;
import static org.junit.jupiter.params.provider.Arguments.argumentSet;

import dev.nthings.tessera.core.Scope;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.core.ViewContext;
import dev.nthings.tessera.support.CssBlocks;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

@DisplayName("Cascade")
class CascadeTest {

  private static final String MOTION_OK = Media.MOTION_SAFE.prelude() + "{";

  static Stream<Arguments> shorthandPairs() {
    return Stream.of(
        argumentSet(
            "padding",
            (StyleBlock) s -> s.p(CssLength.rem(1)),
            (StyleBlock) s -> s.pt(CssLength.rem(2)),
            "padding-block-start"),
        argumentSet(
            "margin",
            (StyleBlock) s -> s.my(CssLength.zero()),
            (StyleBlock) s -> s.mt(CssLength.rem(2)),
            "margin-block-start"),
        argumentSet(
            "inset",
            (StyleBlock) s -> s.inset(CssLength.zero()),
            (StyleBlock) s -> s.insetBlockStart(CssLength.rem(1)),
            "inset-block-start"),
        argumentSet(
            "border",
            (StyleBlock) s -> s.border(Border.hairline(Tokens.BORDER_SUBTLE)),
            (StyleBlock) s -> s.borderInlineEnd(Border.none()),
            "border-inline-end"),
        argumentSet(
            "overflow",
            (StyleBlock) s -> s.overflow(Overflow.HIDDEN),
            (StyleBlock) s -> s.overflowX(Overflow.AUTO),
            "overflow-x"),
        argumentSet(
            "gap",
            (StyleBlock) s -> s.gap(CssLength.rem(0.5)),
            (StyleBlock) s -> s.rowGap(CssLength.rem(1)),
            "row-gap"),
        argumentSet(
            "authored padding",
            (StyleBlock) s -> s.css("padding", "0"),
            (StyleBlock) s -> s.pt(CssLength.rem(2)),
            "padding-block-start"),
        argumentSet(
            "authored grid area",
            (StyleBlock) s -> s.css("grid-area", "1 / 2"),
            (StyleBlock) s -> s.gridColumn(GridPlacement.at(3)),
            "grid-column"),
        argumentSet(
            "authored transition",
            (StyleBlock) s -> s.css("transition", "none"),
            (StyleBlock) s -> s.transition(Transition.controlFeedback()),
            "transition-behavior"),
        argumentSet(
            "white space and wrapping",
            (StyleBlock) s -> s.whiteSpace(WhiteSpace.NOWRAP),
            (StyleBlock) s -> s.textWrap(TextWrap.BALANCE),
            "text-wrap"));
  }

  @ParameterizedTest
  @MethodSource("shorthandPairs")
  @DisplayName("the later of a shorthand and its longhand wins")
  void laterOfShorthandAndLonghandWins(StyleBlock shorthand, StyleBlock longhand, String name) {
    var page =
        renderMain(
            div().styles(shorthand).styles(longhand).text("longhand last"),
            p().styles(longhand).styles(shorthand).text("shorthand last"));

    var longhandLast = properties(page.ruleOf(page.element("main > div")));
    assertThat(longhandLast).endsWith(name);
    assertThat(longhandLast.size()).isGreaterThan(1);
    assertThat(properties(page.ruleOf(page.element("main > p")))).doesNotContain(name);
  }

  @Test
  @DisplayName("an authored longhand refines a transition instead of clearing its timing")
  void authoredLonghandKeepsTheRestOfTheTransition() {
    var page =
        renderMain(
            div()
                .transition(Transition.controlFeedback())
                .css("transition-property", "opacity"));

    assertThat(page.ruleOf(page.element("main > div")))
        .contains("transition-property:opacity;")
        .contains("transition-duration:var(--control-feedback-duration)");
  }

  @Test
  @DisplayName("the last write of a property outside the typed set is emitted last")
  void unknownPropertiesFollowTheirLastWrite() {
    var page =
        renderMain(
            div().css("offset-path", "none").css("offset", "none").css("offset-path", "inherit"));

    assertThat(properties(page.ruleOf(page.element("main > div"))))
        .containsExactly("offset", "offset-path");
  }

  @Test
  @DisplayName("merging replays the other refinement's writes, so its shorthands win")
  void mergeReplaysWrites() {
    var override = new Declarations().my(CssLength.zero());
    var page =
        renderMain(
            div()
                .styles(s ->
                    s.mt(CssLength.rem(2)).textColor(Tokens.TEXT_PRIMARY).mergeFrom(override)));

    assertThat(properties(page.ruleOf(page.element("main > div"))))
        .contains("margin-block", "color")
        .doesNotContain("margin-block-start");
  }

  @Test
  @DisplayName("a later transition, animation or container replaces the whole earlier one")
  void laterCompoundValueReplacesTheWholeEarlierOne() {
    var page =
        renderMain(
            div()
                .transition(Transition.overlayEntry())
                .transition(Transition.controlFeedback())
                .container(Container.named("old", Container.Type.SIZE))
                .container(Container.unnamed(Container.Type.INLINE_SIZE))
                .animation(Animation.revealOnce(Keyframes.FADE_UP).staggerBySiblingIndex(60))
                .animation(Animation.of(Keyframes.FADE_IN, CssDuration.ms(200), Easing.ease())));

    var element = page.element("main > div");
    var rule = page.ruleOf(element);
    assertThat(rule)
        .contains("transition-duration:var(--control-feedback-duration)")
        .contains("container:none / inline-size")
        .contains("transition-behavior:normal")
        .doesNotContain("allow-discrete");
    assertThat(CssBlocks.block(rule, MOTION_OK)).isEqualTo("animation:tessera-fade-in 200ms ease");
  }

  @Test
  @DisplayName("different custom properties never share a generated class")
  void customPropertiesHashDistinctly() {
    var page =
        renderMain(
            div().styles(s -> s.customProperty(CustomProperty.named("col-1"), CssNumber.of(23))),
            p().styles(s -> s.customProperty(CustomProperty.named("col-12"), CssNumber.of(3))));

    assertThat(page.ruleOf(page.element("main > div"))).isEqualTo("--col-1:23");
    assertThat(page.ruleOf(page.element("main > p"))).isEqualTo("--col-12:3");
  }

  @Test
  @DisplayName("states follow State order whatever the call order, with media rules after them")
  void statesFollowStateOrder() {
    var page =
        renderMain(
            button()
                .opacity(1)
                .on(Media.MOTION_SAFE, m -> m.on(State.FOCUS_VISIBLE, s -> s.opacity(0.5)))
                .on(State.DISABLED, s -> s.opacity(0.4))
                .on(State.ACTIVE, s -> s.opacity(0.8))
                .on(State.HOVER, s -> s.opacity(0.9))
                .on(State.HOVER, s -> s.cursor(Cursor.POINTER))
                .text("Save"));

    var rule = page.ruleOf(page.element("button"));
    assertThat(rule)
        .containsSubsequence("&:hover", "&:active", State.DISABLED.prelude(), MOTION_OK);
    assertThat(rule).containsOnlyOnce("&:hover");
    assertThat(CssBlocks.block(rule, State.HOVER.prelude() + "{"))
        .contains("opacity:0.9", "cursor:pointer");
    assertThat(CssBlocks.block(rule, MOTION_OK)).contains("&:focus-visible{opacity:0.5}");
  }

  @Test
  void alternativesMergeInCanonicalOrderAndRemainDistinctFromGroups() {
    var page =
        renderMain(
            div()
                .group(Group.named("row"))
                .child(
                    button()
                        .on(State.DISABLED, s -> s.opacity(0.4))
                        .on(State.anyOf(State.FOCUS_VISIBLE, State.HOVER), s -> s.opacity(0.8))
                        .on(
                            State.anyOf(State.HOVER, State.FOCUS_VISIBLE, State.HOVER),
                            s -> s.underline())
                        .on(State.SELECTED, s -> s.fontWeight(700))
                        .on(
                            Group.named("row").anyOf(State.HOVER, State.FOCUS_VISIBLE),
                            s -> s.opacity(1))
                        .text("Save")));

    var rule = page.ruleOf(page.element("button"));
    var both = ":is(" + State.selector(State.HOVER) + ", :focus-visible)";
    assertThat(rule)
        .containsOnlyOnce("&" + both)
        .contains("underline", "opacity:0.8")
        .containsSubsequence(
            "&" + both,
            "&[aria-selected=\"true\"]",
            State.DISABLED.prelude(),
            ":where(.g-row" + both + ") &");
    assertThat(State.anyOf(State.ACTIVE, State.ACTIVE)).isEqualTo(State.ACTIVE);
  }

  @Test
  @DisplayName("group states follow the element's own states and nest under the marked group")
  void groupStatesStyleDescendants() {
    var row = Group.named("row");
    var page =
        renderMain(
            div()
                .group(row)
                .group(row)
                .child(
                    button()
                        .opacity(0)
                        .on(
                            Media.MOTION_SAFE,
                            m -> m.on(row.state(State.HOVER), s -> s.opacity(0.5)))
                        .on(row.state(State.FOCUS_WITHIN), s -> s.opacity(1))
                        .on(row.state(State.HOVER), s -> s.opacity(1))
                        .on(State.DISABLED, s -> s.opacity(0.4))
                        .text("Edit")),
            new GroupHover(row));

    assertThat(page.element("main > div").className()).isEqualTo("g-row");
    var rule = page.ruleOf(page.element("main > div > button"));
    assertThat(rule)
        .containsSubsequence(
            State.DISABLED.prelude() + "{",
            ":where(.g-row" + State.selector(State.HOVER) + ") &{opacity:1}",
            ":where(.g-row:focus-within) &{opacity:1}",
            MOTION_OK);
    assertThat(CssBlocks.block(rule, MOTION_OK))
        .isEqualTo(":where(.g-row" + State.selector(State.HOVER) + ") &{opacity:0.5}");
    assertThat(page.scopeBody(page.element("section")))
        .contains(":scope a{:where(.g-row:open) &{opacity:0.8}}");
    assertThat(Group.named("row")).isEqualTo(row);
    assertThat(row.state(State.OPEN)).isEqualTo(Group.named("row").state(State.OPEN));
    assertThatIllegalArgumentException().isThrownBy(() -> Group.named("--row"));
  }

  @Test
  @DisplayName("a condition already in force joins the enclosing rule instead of nesting again")
  void conditionsInForceJoinTheEnclosingRule() {
    var wide = Container.unnamed(Container.Type.INLINE_SIZE).atLeast(CssLength.rem(30));
    var page =
        renderMain(
            button()
                .on(State.HOVER, h -> h.opacity(0.9).on(State.HOVER, s -> s.cursor(Cursor.POINTER)))
                .on(wide, c -> c.flexRow().on(wide, s -> s.gap(CssLength.rem(1))))
                .text("Save"),
            new Wide(wide));

    assertThat(page.ruleOf(page.element("button")))
        .isEqualTo(
            "@container (inline-size >= 30rem){flex-direction:row;gap:1rem}"
                + State.HOVER.prelude()
                + "{opacity:0.9;cursor:pointer}");
    assertThat(page.scopeBody(page.element("section")))
        .containsOnlyOnce("@container")
        .contains(":scope p{opacity:0.5}", ":scope a{opacity:0.8}");
  }

  @Test
  @DisplayName("an element's conditions nest in its one rule, with states after container queries")
  void elementConditionsNestInItsRule() {
    var cards = Container.named("cards", Container.Type.INLINE_SIZE);
    var page =
        renderMain(
            div()
                .container(cards)
                .child(
                    button()
                        .styles(s -> s.startingStyle(start -> start.opacity(0)))
                        .on(State.DISABLED, s -> s.bg(Tokens.BORDER_SUBTLE))
                        .on(cards.atLeast(CssLength.rem(30)), s -> s.bg(Tokens.SURFACE_SUBTLE))
                        .bg(Tokens.SURFACE_CARD)
                        .text("Save")));

    var button = page.element("button");
    assertThat(page.ruleOf(button))
        .isEqualTo(
            "background:var(--surface-card)"
                + ";@container cards (inline-size >= 30rem){background:var(--surface-subtle)}"
                + State.DISABLED.prelude()
                + "{background:var(--border-subtle)}"
                + "@starting-style{opacity:0}");
    assertThat(CssBlocks.block(page.css(), "@layer utilities{"))
        .contains("." + button.className() + "{");
    assertThat(page.css()).startsWith("@layer reset, base, theme, components, utilities;");
  }

  @Test
  @DisplayName("overlapping container queries apply in the order each element writes them")
  void containerQueriesKeepTheirOrderPerElement() {
    var cards = Container.unnamed(Container.Type.INLINE_SIZE);
    StyleBlock wide = s -> s.on(cards.atLeast(CssLength.rem(60)), c -> c.gap(CssLength.rem(2)));
    StyleBlock medium = s -> s.on(cards.atLeast(CssLength.rem(30)), c -> c.gap(CssLength.rem(1)));
    var page =
        renderMain(div().styles(wide).text("Wide"), p().styles(medium).styles(wide).text("Both"));

    assertThat(page.ruleOf(page.element("main > p")))
        .containsSubsequence("(inline-size >= 30rem)", "(inline-size >= 60rem)");
  }

  @Test
  @DisplayName("scroll-state and size queries share a container, and SIZE excludes INLINE_SIZE")
  void containerQueries() {
    var bar = Container.named("bar", Container.Type.SCROLL_STATE, Container.Type.INLINE_SIZE);
    var page =
        renderMain(
            div()
                .container(bar)
                .child(
                    p().on(bar.stuck(Container.Edge.TOP), s -> s.opacity(0.9))
                        .on(bar.below(CssLength.rem(36)), s -> s.flexRow())
                        .text("Bar")));

    assertThat(page.ruleOf(page.element("main > div")))
        .contains("container:bar / inline-size scroll-state");
    assertThat(page.ruleOf(page.element("main > div > p")))
        .contains(
            "@container bar scroll-state(stuck: top){", "@container bar (inline-size < 36rem){");
    assertThatIllegalArgumentException()
        .isThrownBy(() -> Container.unnamed(Container.Type.SIZE, Container.Type.INLINE_SIZE));
  }

  @Test
  @DisplayName("scope rules nest states and starting styles, and query groups follow plain rules")
  void scopeRules() {
    var page = renderMain(new Linked());

    var body = page.scopeBody(page.element("nav"));
    assertThat(CssBlocks.block(body, ":scope a{"))
        .contains(State.HOVER.prelude() + "{", "@starting-style{");
    assertThat(body).containsSubsequence(":scope a{", "@container", MOTION_OK);
  }

  @Test
  @DisplayName("structurally equal conditional and scope styles share one rule")
  void equalConditionalStylesShareRules() {
    var wide = Container.unnamed(Container.Type.INLINE_SIZE).atLeast(CssLength.rem(30));
    StyleBlock hover = s -> s.on(State.HOVER, h -> h.opacity(0.8)).on(wide, c -> c.flexRow());
    var page =
        renderMain(
            button().styles(hover).text("One"),
            button().styles(hover).on(State.DISABLED, _ -> {}).text("Two"),
            button()
                .on(State.FOCUS_VISIBLE, h -> h.opacity(0.8))
                .on(wide, c -> c.flexRow())
                .text("Three"),
            new Pulsing(Keyframes.FADE_IN),
            new Pulsing(Keyframes.FADE_IN));

    var buttons = page.elements("button").eachAttr("class");
    assertThat(buttons.get(1)).isEqualTo(buttons.get(0));
    assertThat(buttons.get(2)).isNotEqualTo(buttons.get(0));
    assertThat(page.css()).containsOnlyOnce("." + buttons.get(0) + "{");
    var scopes = page.elements("[data-scope]").eachAttr("data-scope");
    assertThat(scopes).hasSize(2).containsOnly(scopes.getFirst());
    assertThat(page.css()).containsOnlyOnce("[data-scope=\"" + scopes.getFirst() + "\"]");
  }

  static Stream<Arguments> reveals() {
    return Stream.of(
        argumentSet(
            "view timeline",
            Animation.enterViewport(Keyframes.FADE_UP),
            List.of("animation-timeline", "animation-range")),
        argumentSet(
            "own scroll", Animation.ownScroll(Keyframes.FADE_UP), List.of("animation-timeline")),
        argumentSet(
            "one-shot trigger",
            Animation.revealOnce(Keyframes.FADE_UP).staggerBySiblingIndex(60),
            List.of("animation-delay", "timeline-trigger", "animation-trigger")));
  }

  @ParameterizedTest
  @MethodSource("reveals")
  @DisplayName("reveals run only without reduced motion, with the shorthand before its longhands")
  void revealsRespectReducedMotion(Animation reveal, List<String> longhands) {
    var page =
        renderMain(
            section().animation(reveal).child(p().text("One")),
            section().animation(reveal).child(p().text("Two")));

    var rule = page.ruleOf(page.element("section"));
    assertThat(rule).startsWith(MOTION_OK);
    var animated = properties(CssBlocks.block(rule, MOTION_OK));
    assertThat(animated.getFirst()).isEqualTo("animation");
    assertThat(animated).containsAll(longhands);
    assertThat(page.css()).containsOnlyOnce("@keyframes tessera-fade-up{");
  }

  @Test
  @DisplayName("keyframes used only in an id scope are registered once")
  void scopeAnimationsRegisterKeyframes() {
    var pulse =
        Keyframes.named("pulse")
            .start(s -> s.opacity(1))
            .at(50, s -> s.opacity(0.5))
            .end(s -> s.opacity(1));
    var page = renderMain(new Pulsing(pulse), new Pulsing(pulse));

    assertThat(page.css()).containsOnlyOnce("@keyframes pulse{");
    assertThat(CssBlocks.block(page.scopeBody(page.element("div")), MOTION_OK))
        .contains("animation:pulse ");
  }

  @Test
  @DisplayName("animations and keyframes validate their input")
  void animationValidation() {
    assertThatIllegalArgumentException()
        .isThrownBy(() -> Animation.enterViewport(Keyframes.named("empty")));
    assertThatIllegalArgumentException()
        .isThrownBy(() -> Keyframes.named("x").at(120, s -> s.opacity(1)));
    assertThatIllegalArgumentException()
        .isThrownBy(() -> Animation.enterViewport(Keyframes.FADE_IN).staggerBySiblingIndex(-1));
    assertThatIllegalStateException()
        .isThrownBy(() ->
            Animation.of(Keyframes.FADE_IN, CssDuration.ms(200), Easing.ease())
                .along(TimelineAxis.INLINE));
  }

  /// Property names of a declaration block, in emission order; nested rules are skipped.
  private static List<String> properties(String body) {
    var depth = 0;
    var flat = new StringBuilder();
    for (var c : body.toCharArray()) {
      if (c == '{') {
        depth++;
      } else if (c == '}') {
        depth--;
        flat.append(';');
      } else if (depth == 0) {
        flat.append(c);
      }
    }
    return Arrays.stream(flat.toString().split(";"))
        .filter(declaration -> declaration.contains(":"))
        .map(declaration -> declaration.substring(0, declaration.indexOf(':')).strip())
        .toList();
  }

  private record Linked() implements Scope {
    @Override
    public void configureScope(ScopeStyle scope) {
      scope
          .select(
              ":scope a",
              s ->
                  s.opacity(1)
                      .on(State.HOVER, h -> h.opacity(0.8))
                      .startingStyle(start -> start.opacity(0)))
          .on(
              Container.unnamed(Container.Type.INLINE_SIZE).atLeast(CssLength.rem(48)),
              c -> c.root(s -> s.flexRow()))
          .on(Media.MOTION_SAFE, m -> m.root(s -> s.opacity(1)));
    }

    @Override
    public TagElement expand(ViewContext context) {
      return nav().child(a("/home").text("Home"));
    }
  }

  private record GroupHover(Group group) implements Scope {
    @Override
    public void configureScope(ScopeStyle scope) {
      scope.select(":scope a", s -> s.on(group.state(State.OPEN), o -> o.opacity(0.8)));
    }

    @Override
    public TagElement expand(ViewContext context) {
      return section().child(a("/home").text("Home"));
    }
  }

  private record Wide(Condition.Query wide) implements Scope {
    @Override
    public void configureScope(ScopeStyle scope) {
      scope.on(
          wide,
          w ->
              w.select(":scope p", s -> s.opacity(0.5))
                  .on(wide, i -> i.select(":scope a", s -> s.opacity(0.8))));
    }

    @Override
    public TagElement expand(ViewContext context) {
      return section().child(p().text("Wide"));
    }
  }

  private record Pulsing(Keyframes pulse) implements Scope {
    @Override
    public void configureScope(ScopeStyle scope) {
      scope.root(s -> s.animation(Animation.of(pulse, CssDuration.ms(800), Easing.ease())));
    }

    @Override
    public TagElement expand(ViewContext context) {
      return div().text("pulsing");
    }
  }
}
