package dev.nthings.tessera.internal.live;

import static dev.nthings.tessera.core.Elements.article;
import static dev.nthings.tessera.core.Elements.dialog;
import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.core.Elements.fragment;
import static dev.nthings.tessera.core.Elements.main;
import static dev.nthings.tessera.core.Elements.p;
import static dev.nthings.tessera.core.Elements.section;
import static dev.nthings.tessera.css.CssLength.px;
import static dev.nthings.tessera.css.CssLength.rem;
import static dev.nthings.tessera.internal.live.LiveDom.page;
import static dev.nthings.tessera.support.Snapshots.render;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.junit.jupiter.params.provider.Arguments.argumentSet;

import dev.nthings.tessera.components.Card;
import dev.nthings.tessera.core.DocumentContent;
import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.core.PopoverMode;
import dev.nthings.tessera.core.Scope;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.core.ViewContext;
import dev.nthings.tessera.css.Container;
import dev.nthings.tessera.css.ContentFrame;
import dev.nthings.tessera.css.Layout;
import dev.nthings.tessera.css.ScopeBlock;
import dev.nthings.tessera.css.ScopeStyle;
import dev.nthings.tessera.css.TrackList;
import dev.nthings.tessera.document.DocumentContext;
import dev.nthings.tessera.document.DocumentElement;
import dev.nthings.tessera.document.DocumentScope;
import dev.nthings.tessera.document.Documents;
import dev.nthings.tessera.support.Diagnostics;
import dev.nthings.tessera.support.Diagnostics.Found;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

@DisplayName("Placement of content frame children in both backends")
class FramePlacementTest {
  private static final ContentFrame FRAME = Layout.frame(rem(40), rem(60), rem(1));

  private static TagElement frame() {
    return article().styles(FRAME);
  }

  private static TagElement paragraph() {
    return p().text("Coastal light");
  }

  static Stream<Arguments> unplaced() {
    return Stream.of(
        argumentSet("element", frame().child(paragraph()), "p"),
        argumentSet(
            "one of several",
            frame().children(paragraph().styles(FRAME.content()), div().styles(FRAME.full()), p()),
            "p"),
        argumentSet("inside a fragment", frame().child(fragment().child(paragraph())), "p"),
        argumentSet("keyed", frame().child(paragraph().key("intro")), "p"),
        argumentSet("with only a row", frame().child(paragraph().rowSpan(2)), "p"),
        argumentSet(
            "inside a band", frame().child(section().styles(FRAME.band()).child(paragraph())), "p"),
        argumentSet("component", frame().child(Card.of("Tides")), "article"),
        argumentSet(
            "nested frame", frame().child(section().styles(FRAME).rowGap(rem(1))), "section"),
        argumentSet("text", frame().text("Coastal light"), "article"),
        argumentSet(
            "in a scope that styles other properties",
            new Styled(s -> s.select(":scope > p", rule -> rule.p(rem(1))), paragraph()),
            "p"),
        argumentSet(
            "in a scope that places only its root",
            new Styled(s -> s.root(FRAME.content()), paragraph()),
            "p"));
  }

  @ParameterizedTest
  @MethodSource("unplaced")
  @DisplayName("a child or text without a placement is reported")
  void reportsMissingPlacement(IntoElement content, String tag) {
    var expected = tuple("frame-placement", tag);
    assertThat(Diagnostics.of(() -> page(main().child(content))))
        .extracting(Found::rule, Found::tag)
        .containsExactly(expected);
    assertThat(Diagnostics.of(() -> render(main().child(content))))
        .extracting(Found::rule, Found::tag)
        .containsExactly(expected);
  }

  static Stream<Arguments> accepted() {
    var wide = Container.unnamed(Container.Type.INLINE_SIZE).atLeast(rem(30));
    return Stream.of(
        argumentSet(
            "every placement",
            frame()
                .children(
                    paragraph().styles(FRAME.content()),
                    div().styles(FRAME.wide()).child(paragraph()),
                    section().styles(FRAME.band()).child(paragraph().styles(FRAME.content())))),
        argumentSet(
            "conditional placement",
            frame().child(paragraph().on(wide, s -> s.styles(FRAME.wide())))),
        argumentSet("live placement", frame().child(paragraph().live(s -> s.styles(FRAME.wide())))),
        argumentSet(
            "authored grid-area", frame().child(paragraph().css("grid-area", "1 / 3 / 2 / 4"))),
        argumentSet(
            "component placed through its root",
            frame().child(Card.of("Tides").scopeStyles(s -> s.root(FRAME.content())))),
        argumentSet(
            "children placed by a scoped selector",
            new Styled(s -> s.select(":scope > p", FRAME.content()), paragraph())),
        argumentSet(
            "children placed by an authored rule",
            new Styled(
                s -> s.stylesheet(":scope > p { grid-column: copy-start / copy-end }"),
                paragraph())),
        argumentSet(
            "children placed by a grouped query",
            new Styled(
                s -> s.on(wide, rules -> rules.select(":scope > p", FRAME.content())),
                paragraph())),
        argumentSet(
            "children that take no grid cell",
            frame()
                .children(
                    paragraph().absolute(),
                    paragraph().hidden(),
                    paragraph().css("display", "contents"),
                    paragraph().boolAttr("hidden"),
                    paragraph().popover(PopoverMode.AUTO),
                    dialog().ariaLabel("Tides"))),
        argumentSet("blank text", frame().text(" \n ")),
        argumentSet(
            "tooltip of a placed child",
            frame()
                .child(
                    paragraph().styles(FRAME.content()).tooltip(tip -> tip.text("At high tide")))),
        argumentSet(
            "columns replaced after the frame",
            frame().gridColumns(TrackList.equal(2)).child(paragraph())),
        argumentSet("display replaced after the frame", frame().block().child(paragraph())),
        argumentSet("another grid", div().gridAutoFit(px(200)).child(paragraph())));
  }

  @ParameterizedTest
  @MethodSource("accepted")
  @DisplayName("placed children and children outside the grid are accepted")
  void acceptsPlacedChildren(IntoElement content) {
    page(main().child(content));
    render(main().child(content));
  }

  @Test
  @DisplayName("late content is checked in the frame, deferred content where it moves")
  void documentContentIsCheckedWhereItLands() {
    var late = DocumentElement.of(frame()).child(Documents.late(_ -> paragraph()));
    var deferred = DocumentElement.of(frame()).child(Documents.deferred(paragraph()));

    assertThat(Diagnostics.rules(() -> page(late))).containsExactly("frame-placement");
    assertThat(page(deferred).select("body > p").text()).isEqualTo("Coastal light");
  }

  /// A document scope whose rules place paragraphs, holding `content`.
  private record Placing(DocumentContent content) implements DocumentScope {
    @Override
    public void configureScope(ScopeStyle scope) {
      scope.select("p", FRAME.content());
    }

    @Override
    public DocumentElement expand(DocumentContext context) {
      return DocumentElement.of(div()).child(content);
    }
  }

  @Test
  @DisplayName("a deferred frame leaves the reach of the scope that placed it")
  void deferredFrameLeavesScopeStyles() {
    var unplaced = frame().child(paragraph());

    page(DocumentElement.of(main()).child(new Placing(unplaced)));
    assertThat(
            Diagnostics.rules(() ->
                page(DocumentElement.of(main()).child(new Placing(Documents.deferred(unplaced))))))
        .containsExactly("frame-placement");
  }

  /// A frame that is the root of a scope with `styles`.
  private record Styled(ScopeBlock styles, IntoElement content) implements Scope {
    @Override
    public void configureScope(ScopeStyle scope) {
      styles.configure(scope);
    }

    @Override
    public TagElement expand(ViewContext context) {
      return frame().child(content);
    }
  }
}
