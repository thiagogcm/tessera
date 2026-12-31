package dev.nthings.tessera.components;

import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.core.Elements.h3;
import static dev.nthings.tessera.core.Elements.p;
import static dev.nthings.tessera.core.Elements.span;

import dev.nthings.tessera.core.Command;
import dev.nthings.tessera.core.Content;
import dev.nthings.tessera.core.Element;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.Role;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.core.ViewContext;
import dev.nthings.tessera.css.Animatable;
import dev.nthings.tessera.css.Border;
import dev.nthings.tessera.css.Container;
import dev.nthings.tessera.css.Counter;
import dev.nthings.tessera.css.CssColor;
import dev.nthings.tessera.css.CssContent;
import dev.nthings.tessera.css.CssDuration;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.Cursor;
import dev.nthings.tessera.css.Easing;
import dev.nthings.tessera.css.Media;
import dev.nthings.tessera.css.Overflow;
import dev.nthings.tessera.css.Overscroll;
import dev.nthings.tessera.css.ScrollAxis;
import dev.nthings.tessera.css.ScrollMarkerGroup;
import dev.nthings.tessera.css.Shadow;
import dev.nthings.tessera.css.SnapAlign;
import dev.nthings.tessera.css.TextWrap;
import dev.nthings.tessera.css.Tokens;
import dev.nthings.tessera.css.Tone;
import dev.nthings.tessera.css.Transition;
import dev.nthings.tessera.css.Translation;
import dev.nthings.tessera.internal.authoring.AuthoringAccess;
import dev.nthings.tessera.internal.authoring.BundledBehavior;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

/// Horizontal carousel of slides that snap into place as the user scrolls. Create one with
/// [#of(String)]; the track is a focusable region named by that label. By default it needs no
/// script: Chromium shows native previous and next buttons and slide markers, and other browsers
/// keep the scrollable track. Call [#previousButton()] / [#nextButton()] or [#trackRef()] to place
/// custom buttons anywhere on the page (such as a section header row) that work in both Chromium
/// and Firefox through invoker commands.
///
/// Without a [#scopeId(String)], the compiler numbers instances `carousel-<n>`.
public final class Carousel extends BuiltinScope<Carousel> {

  /// Custom invoker command scrolling the carousel track one slide backward.
  public static final Command PREVIOUS = Command.custom("tessera-carousel", "prev");

  /// Custom invoker command scrolling the carousel track one slide forward.
  public static final Command NEXT = Command.custom("tessera-carousel", "next");

  private static final Counter ITEM_COUNTER = Counter.named("carousel-item");

  /// Each slide is a scroll-state container, so its card can react while it is snapped.
  private static final Container ITEM = Container.unnamed(Container.Type.SCROLL_STATE);

  private final String label;
  private final List<Element> slides = new ArrayList<>();
  private String previousLabel = "Previous slide";
  private String nextLabel = "Next slide";
  private String slideLabel = "Slide";

  /// The ref bound to the track, or `null` while no external control needs one.
  private @Nullable ElementRef track;

  private Carousel(String label) {
    this.label = label;
  }

  /// Creates an empty carousel whose track region is named `label`. Throws IllegalArgumentException
  /// if `label` is blank, which would leave the region unnamed.
  public static Carousel of(String label) {
    if (label.isBlank()) {
      throw new IllegalArgumentException("A carousel label must not be blank");
    }
    return new Carousel(label);
  }

  /// Returns the ref bound to the scrollable track and enables external controls (suppressing
  /// overlaid `::scroll-button` controls and loading `tessera-carousel.js` once per page).
  public ElementRef trackRef() {
    if (track == null) {
      track = ElementRef.scoped("track");
    }
    return track;
  }

  /// Binds the track to `trackRef` instead of a generated ref and enables external controls.
  public Carousel bindTrack(ElementRef trackRef) {
    track = trackRef;
    return this;
  }

  /// Names the controls: the previous and next buttons, and each marker, whose name is `slide` and
  /// its number. The defaults are `Previous slide`, `Next slide` and `Slide`. Call it before
  /// [#previousButton()] and [#nextButton()].
  public Carousel controlLabels(String previous, String next, String slide) {
    previousLabel = previous;
    nextLabel = next;
    slideLabel = slide;
    return this;
  }

  /// Returns a button wired via [#PREVIOUS] to scroll this carousel one slide backward.
  public Button previousButton() {
    return control(previousLabel, "←", PREVIOUS);
  }

  /// Returns a button wired via [#NEXT] to scroll this carousel one slide forward.
  public Button nextButton() {
    return control(nextLabel, "→", NEXT);
  }

  private Button control(String label, String arrow, Command command) {
    return Button.of(label, span(arrow))
        .tone(Tone.NEUTRAL)
        .variant(Variant.OUTLINE)
        .size(Size.SM)
        .command(trackRef(), command);
  }

  /// Adds a slide with an `h3` title and a muted summary. The heading level does not follow the
  /// page outline.
  public Carousel slide(String title, String summary) {
    return slide(
        div()
            .flex()
            .flexCol()
            .gap(Tokens.SPACE_2)
            .children(
                h3().fontSize(Tokens.FONT_SIZE_LG).textWrap(TextWrap.BALANCE).text(title),
                p().textColor(Tokens.TEXT_MUTED).textWrap(TextWrap.PRETTY).text(summary)));
  }

  /// Adds a slide whose body is `content`.
  public Carousel slide(Content content) {
    slides.add(content.intoElement());
    return this;
  }

  @Override
  public Carousel self() {
    return this;
  }

  @Override
  TagElement expand(ViewContext context) {
    var root = div().role(Role.REGION).ariaLabel(label).tabIndex(0);
    if (track != null) {
      root.id(track).boolAttr("data-tessera-carousel");
      AuthoringAccess.get().tag(root).behavior = BundledBehavior.CAROUSEL;
    }
    for (var slide : slides) {
      root.child(
          div()
              .attr("class", "carousel-item")
              .child(div().attr("class", "carousel-card").child(slide)));
    }
    return root;
  }

  @Override
  void configureScope(ComponentStyle<Carousel> scope) {
    scope
        .root(s ->
            s.flex()
                .gap(Tokens.SPACE_4)
                .overflowX(Overflow.AUTO)
                .scrollSnapMandatory(ScrollAxis.X)
                .scrollMarkerGroup(ScrollMarkerGroup.AFTER)
                .overscrollBehaviorX(Overscroll.CONTAIN)
                .scrollbarWidthNone()
                .counterReset(ITEM_COUNTER)
                .py(Tokens.SPACE_2))
        .select(
            ":scope > .carousel-item",
            s ->
                s.flexShrink(0)
                    .inlineSize(CssLength.min(CssLength.rem(22), CssLength.pct(82)))
                    .scrollSnapAlign(SnapAlign.CENTER)
                    .counterIncrement(ITEM_COUNTER)
                    .container(ITEM))
        .select(
            ":scope > .carousel-item > .carousel-card",
            s ->
                s.p(Tokens.SPACE_5)
                    .blockSize(CssLength.pct(100))
                    .rounded(Tokens.RADIUS_XL)
                    .bg(Tokens.SURFACE_CARD)
                    .border(Border.solid(CssLength.px(2), Tokens.BORDER_SUBTLE)))
        .select(
            ":scope::scroll-marker-group",
            s -> s.flex().itemsCenter().justifyCenter().gap(Tokens.SPACE_2).pt(Tokens.SPACE_3))
        .select(
            ":scope > .carousel-item::scroll-marker",
            s ->
                s.content(
                        CssContent.withAlternative(
                            CssContent.empty(),
                            CssContent.text(slideLabel + " "),
                            CssContent.counter(ITEM_COUNTER)))
                    .inlineSize(CssLength.rem(0.625))
                    .blockSize(CssLength.rem(0.625))
                    .rounded(Tokens.RADIUS_FULL)
                    .bg(Tokens.BORDER_SUBTLE)
                    .border(Border.none())
                    .cursor(Cursor.POINTER))
        .select(
            ":scope > .carousel-item::scroll-marker:target-current",
            s -> s.bg(Tokens.ACCENT_PRIMARY).inlineSize(CssLength.rem(1.5)));
    if (track == null) {
      // Native prev/next (::scroll-button) overlaid on the track edges.
      scope
          .select(
              ":scope::scroll-button(*)",
              s ->
                  s.absolute()
                      .positionAnchorAuto()
                      .insetBlockStart(CssLength.anchor(CssLength.AnchorSide.CENTER))
                      .translate(Translation.y(CssLength.pct(-50)))
                      .inlineSize(CssLength.rem(2.25))
                      .blockSize(CssLength.rem(2.25))
                      .rounded(Tokens.RADIUS_FULL)
                      .bg(Tokens.SURFACE_CARD)
                      .textColor(Tokens.TEXT_PRIMARY)
                      .border(Border.hairline(Tokens.BORDER_SUBTLE))
                      .shadow(
                          Shadow.drop(
                              CssLength.px(4),
                              CssLength.px(12),
                              CssLength.px(-4),
                              CssColor.oklch(0, 0, 0, 0.2)))
                      .fontSize(Tokens.FONT_SIZE_LG)
                      .cursor(Cursor.POINTER)
                      .zIndex(1))
          .select(
              ":scope::scroll-button(inline-start)",
              s ->
                  s.content(CssContent.labelled("‹", previousLabel))
                      .insetInlineStart(
                          CssLength.anchor(CssLength.AnchorSide.INSIDE).plus(CssLength.rem(0.5))))
          .select(
              ":scope::scroll-button(inline-end)",
              s ->
                  s.content(CssContent.labelled("›", nextLabel))
                      .insetInlineEnd(
                          CssLength.anchor(CssLength.AnchorSide.INSIDE).plus(CssLength.rem(0.5))))
          .select(":scope::scroll-button(*):disabled", s -> s.opacity(0.35).cursor(Cursor.DEFAULT));
    }
    scope.on(
        Media.MOTION_SAFE,
        m ->
            m.select(":scope", s -> s.scrollBehaviorSmooth())
                .select(
                    ":scope > .carousel-item > .carousel-card",
                    s ->
                        s.transition(
                            Transition.of(
                                CssDuration.ms(250),
                                Easing.ease(),
                                Animatable.BORDER_COLOR,
                                Animatable.BOX_SHADOW)))
                .select(
                    ":scope > .carousel-item::scroll-marker",
                    s ->
                        s.transition(
                            Transition.of(
                                CssDuration.ms(200),
                                Easing.ease(),
                                Animatable.INLINE_SIZE,
                                Animatable.BACKGROUND_COLOR)))
                .on(
                    ITEM.snapped(ScrollAxis.X),
                    c ->
                        c.select(
                            ":scope > .carousel-item > .carousel-card",
                            s ->
                                s.borderColor(Tokens.ACCENT_PRIMARY)
                                    .shadow(
                                        Shadow.drop(
                                            CssLength.px(12),
                                            CssLength.px(24),
                                            CssLength.px(-6),
                                            CssColor.oklch(0, 0, 0, 0.14))))));
  }
}
