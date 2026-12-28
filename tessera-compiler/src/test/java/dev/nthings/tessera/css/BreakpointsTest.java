package dev.nthings.tessera.css;

import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.css.CssLength.px;
import static dev.nthings.tessera.css.CssLength.rem;
import static dev.nthings.tessera.support.HtmlAssertions.assertThat;
import static dev.nthings.tessera.support.HtmlAssertions.assertThatIllegalArgumentException;
import static dev.nthings.tessera.support.RenderedPage.renderMain;

import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.components.Callout;
import dev.nthings.tessera.components.StyleRecipe;
import dev.nthings.tessera.components.Variant;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.page.PageDocument;
import java.util.ArrayList;
import org.junit.jupiter.api.Test;

class BreakpointsTest {
  private enum View {
    FULL,
    STACKED,
    SIDE
  }

  private static final Container FRAME = Container.named("guide", Container.Type.INLINE_SIZE);
  private static final Breakpoints<View> SIZES =
      Breakpoints.of(FRAME, View.STACKED).at(rem(36), View.SIDE).at(rem(60), View.FULL);

  @Test
  void selectsPresetsOncePerRangeForEachReceiver() {
    var visits = new ArrayList<View>();
    var labels =
        StyleRecipe.element(Variant.SOLID, View.STACKED, s -> s.fontWeight(450))
            .size(View.SIDE, s -> s.fontWeight(550))
            .size(View.FULL, s -> s.fontWeight(650));
    var panels =
        StyleRecipe.component(
                Callout.class,
                Variant.SOLID,
                View.STACKED,
                s -> s.part(Callout.ICON, i -> i.inlineSize(px(19))))
            .size(View.FULL, s -> s.part(Callout.ICON, i -> i.inlineSize(px(29))));
    var body =
        Elements.main(
            div()
                .container(FRAME)
                .children(
                    div().responsive(SIZES, labels::forSize),
                    Callout.of(Callout.Kind.NOTE, "Details")
                        .scopeStyles(s -> s.responsive(SIZES, panels::forSize))));
    var css =
        Compiler.forPage()
            .withDocumentStyles(s ->
                s.responsive(
                    SIZES,
                    mode -> {
                      visits.add(mode);
                      return scope -> scope.select("h2", v -> v.styles(labels.forSize(mode)));
                    }))
            .compile(PageDocument.of("Demo", body))
            .css();
    assertThat(visits).containsExactlyElementsOf(SIZES.modes());
    assertThat(css)
        .containsSubsequence(
            "font-weight:450",
            "font-weight:550",
            "font-weight:650",
            "font-weight:450",
            "font-weight:550",
            "font-weight:650")
        .containsSubsequence("inline-size:19px", "inline-size:19px", "inline-size:29px");
  }

  @Test
  void emitsAdjacentRangesInRegistrationOrder() {
    var page =
        renderMain(
            div()
                .container(FRAME)
                .child(
                    div()
                        .responsive(
                            SIZES,
                            (mode, s) ->
                                s.inlineSize(
                                    switch (mode) {
                                      case STACKED -> px(18);
                                      case SIDE -> px(24);
                                      case FULL -> px(32);
                                    }))
                        .on(SIZES.only(View.SIDE), s -> s.on(State.HOVER, h -> h.opacity(0.75)))));
    assertThat(SIZES.modes()).containsExactly(View.STACKED, View.SIDE, View.FULL);
    assertThat(page.css())
        .containsSubsequence(
            "@container guide (inline-size < 36rem)",
            "inline-size:18px",
            "@container guide (36rem <= inline-size < 60rem)",
            "inline-size:24px",
            "@container guide (inline-size >= 60rem)",
            "inline-size:32px")
        .contains(":hover", "opacity:0.75");
  }

  @Test
  void laterCumulativeQueriesOverrideResponsiveStylesInWrittenOrder() {
    var page =
        renderMain(
            div()
                .container(FRAME)
                .child(
                    div()
                        .responsive(SIZES, (_, s) -> s.opacity(0.9))
                        .on(SIZES.atLeast(View.SIDE), s -> s.inlineSize(px(24)))
                        .on(SIZES.atLeast(View.FULL), s -> s.inlineSize(px(32)))
                        .on(SIZES.atLeast(View.FULL), s -> s.blockSize(px(12)))));
    assertThat(page.css())
        .containsSubsequence(
            "@container guide (inline-size >= 60rem){opacity:0.9}",
            "@container guide (inline-size >= 36rem){inline-size:24px}",
            "@container guide (inline-size >= 60rem){",
            "inline-size:32px")
        .containsOnlyOnce("inline-size:32px")
        .contains("block-size:12px");
  }

  @Test
  void laterScopeQueriesOverrideResponsiveRulesInWrittenOrder() {
    var page =
        renderMain(
            div()
                .container(FRAME)
                .child(
                    Callout.of(Callout.Kind.NOTE, "Details")
                        .scopeStyles(scope ->
                            scope
                                .responsive(
                                    SIZES,
                                    (_, view) -> view.part(Callout.ICON, s -> s.opacity(0.9)))
                                .on(
                                    SIZES.below(View.FULL),
                                    view -> view.part(Callout.ICON, s -> s.inlineSize(px(24))))
                                .on(
                                    SIZES.below(View.SIDE),
                                    view -> view.part(Callout.ICON, s -> s.inlineSize(px(18)))))));
    assertThat(page.css())
        .containsSubsequence(
            "@container guide (inline-size < 36rem)",
            "opacity:0.9",
            "@container guide (inline-size < 60rem)",
            "inline-size:24px",
            "@container guide (inline-size < 36rem)",
            "inline-size:18px");
  }

  @Test
  void resolvesPartsInsideEachRange() {
    var page =
        renderMain(
            div()
                .container(FRAME)
                .child(
                    Callout.of(Callout.Kind.NOTE, "Details")
                        .scopeStyles(scope ->
                            scope.responsive(
                                SIZES,
                                (mode, view) ->
                                    view.part(
                                        Callout.ICON,
                                        s -> s.inlineSize(mode == View.FULL ? px(28) : px(20)))))));
    assertThat(page.css())
        .contains(
            "@container guide (inline-size < 36rem){:scope > .callout-header > .callout-icon{inline-size:20px}",
            "@container guide (inline-size >= 60rem){:scope > .callout-header > .callout-icon{inline-size:28px}");
  }

  @Test
  void retainsSingleModeAndExposesCumulativeConditions() {
    var frame = Container.unnamed(Container.Type.SIZE);
    var base = Breakpoints.of(frame, View.STACKED);
    var pair = base.at(px(400), View.SIDE);
    assertThat(base.modes()).containsExactly(View.STACKED);
    assertThat(base.only(View.STACKED)).isEqualTo(frame.atLeast(px(0)));
    assertThat(pair.atLeast(View.SIDE)).isEqualTo(frame.atLeast(px(400)));
    assertThat(pair.below(View.SIDE)).isEqualTo(frame.below(px(400)));
    assertThatIllegalArgumentException().isThrownBy(() -> pair.below(View.STACKED));
    assertThatIllegalArgumentException().isThrownBy(() -> pair.only(View.FULL));
  }

  @Test
  void rejectsAmbiguousOrUnreachableRanges() {
    var base = Breakpoints.of(FRAME, View.STACKED);
    var pair = base.at(rem(30), View.SIDE);
    assertThatIllegalArgumentException().isThrownBy(() -> pair.at(rem(40), View.STACKED));
    for (var invalid : new CssLength[] {px(0), rem(-1), CssLength.auto(), CssLength.pct(40)}) {
      assertThatIllegalArgumentException().isThrownBy(() -> base.at(invalid, View.FULL));
    }
    for (var invalid : new CssLength[] {rem(29), rem(30), rem(30.0001), px(400)}) {
      assertThatIllegalArgumentException().isThrownBy(() -> pair.at(invalid, View.FULL));
    }
    assertThatIllegalArgumentException()
        .isThrownBy(
            () -> Breakpoints.of(Container.unnamed(Container.Type.SCROLL_STATE), View.STACKED));
  }
}
