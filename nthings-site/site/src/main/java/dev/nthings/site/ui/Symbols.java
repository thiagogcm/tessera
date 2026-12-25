package dev.nthings.site.ui;

import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.px;
import static dev.nthings.tessera.css.CssLength.rem;
import static dev.nthings.tessera.css.CssLength.zero;

import dev.nthings.site.design.Look;
import dev.nthings.site.examples.Card;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.PopoverMode;
import dev.nthings.tessera.core.Role;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.css.*;
import dev.nthings.tessera.document.DocumentContext;
import dev.nthings.tessera.document.DocumentElement;
import dev.nthings.tessera.document.DocumentScope;
import dev.nthings.tessera.document.PageScript;
import java.util.List;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/// The cards of the names in the code samples of one page. Each shows while a name that
/// [Symbol#name()] made is hovered or focused.
public record Symbols(List<Symbol> symbols) implements DocumentScope {

  /// A name in code and where it leads, if it leads anywhere. `destination` says that in words.
  public record Symbol(
      ElementRef ref, Card card, @Nullable String href, @Nullable String destination) {

    /// The element around one use of the name. Only the first use on a page is a tab stop and
    /// always underlined. The others come forward when the reader turns to the example. A mistake
    /// is always underlined, as in an editor.
    TagElement name(boolean first) {
      if (card.isMistake()) {
        return span()
            .ariaDescribedBy(ref)
            .attr("data-name", "")
            .underline(UnderlineStyle.WAVY, Tokens.STATUS_DANGER)
            .tabIndex(first ? 0 : -1);
      }
      StyleBlock marked = s -> s.underline(UnderlineStyle.DOTTED, Look.TRACE);
      var name = href == null ? span() : a(href);
      name.ariaDescribedBy(ref)
          .attr("data-name", "")
          .underline(UnderlineStyle.DOTTED, first ? Look.TRACE : CssColor.transparent())
          .on(EXAMPLE.state(State.HOVER), marked)
          .on(EXAMPLE.state(State.FOCUS_WITHIN), marked);
      return href == null || !first ? name.tabIndex(first ? 0 : -1) : name;
    }
  }

  /// A code sample with names.
  static final Group EXAMPLE = Group.named("example");

  private static final PageScript SCRIPT =
      PageScript.fromResource("symbols", Symbols.class, "/dev/nthings/site/scripts/symbols.js");

  private static final Container FRAME = Container.named("symbols", Container.Type.INLINE_SIZE);

  private static final Pattern WORD =
      Pattern.compile(
          "(?<keyword>\\b(?:static|sealed|class|interface|record|enum|extends|super|throws|void"
              + "|boolean|byte|short|char|int|long|float|double)\\b)"
              + "|(?<meta>@\\w+)|(?<type>\\b[A-Z]\\w*\\b)");

  @Override
  public String scopeName() {
    return "symbols";
  }

  @Override
  public void configureScope(ScopeStyle scope) {
    StyleBlock closed = s -> s.opacity(0).translate(Translation.y(px(-4)));
    scope
        .root(s -> s.container(FRAME))
        .select(
            ":scope > [popover]",
            s ->
                s.bg(Tokens.SURFACE_CARD)
                    .textColor(Tokens.TEXT_PRIMARY)
                    .border(Border.hairline(Look.RULE))
                    .borderBlockStart(Border.solid(px(3), Look.SIGNAL_LINE))
                    .rounded(Tokens.RADIUS_SM)
                    .fontSize(Tokens.FONT_SIZE_SM)
                    .lineHeight(1.45)
                    .shadow(Shadow.drop(px(8), px(24), CssColor.oklch(20, 0.05, 262, 0.22))))
        .select(
            ":scope .head",
            s ->
                s.flex()
                    .justifyBetween()
                    .gap(rem(1.5))
                    .px(rem(0.875))
                    .pt(rem(0.5))
                    .fontSize(Tokens.FONT_SIZE_XS)
                    .fontStretch(92)
                    .textColor(Tokens.TEXT_MUTED))
        .select(":scope .head > :first-child", s -> s.fontWeight(680).whiteSpace(WhiteSpace.NOWRAP))
        .select(":scope .head > :last-child", s -> s.overflowWrapAnywhere())
        .select(
            ":scope > .mistake", s -> s.borderBlockStart(Border.solid(px(3), Tokens.STATUS_DANGER)))
        .select(":scope .mistake .head", s -> s.textColor(Tokens.STATUS_DANGER_TEXT))
        .select(":scope code", s -> s.fontFamily(Tokens.FONT_MONO).fontStretch(80))
        .select(":scope .about code", s -> s.fontSize(CssLength.em(0.875)))
        .select(
            ":scope .signature",
            s ->
                s.px(rem(0.875))
                    .py(rem(0.375))
                    .whiteSpace(WhiteSpace.PRE_WRAP)
                    .overflowWrapAnywhere()
                    .fontSize(rem(0.8125))
                    .lineHeight(1.55))
        .select(":scope .keyword", s -> s.textColor(Tokens.SYNTAX_KEYWORD))
        .select(":scope .type", s -> s.textColor(Tokens.SYNTAX_TYPE))
        .select(":scope .meta", s -> s.textColor(Tokens.SYNTAX_META))
        .select(":scope .about", s -> s.px(rem(0.875)).pb(rem(0.625)))
        .select(
            ":scope .destination",
            s ->
                s.px(rem(0.875))
                    .py(rem(0.4375))
                    .bg(Tokens.SURFACE_SUBTLE)
                    .borderBlockStart(Border.hairline(Tokens.BORDER_SUBTLE))
                    .fontSize(Tokens.FONT_SIZE_XS)
                    .fontStretch(92)
                    .textColor(Tokens.TEXT_MUTED))
        .on(
            FRAME.atLeast(rem(32)),
            wide ->
                wide.select(
                    ":scope > [popover]",
                    s ->
                        s.positionArea(
                                PositionArea.of(
                                    PositionArea.Part.BLOCK_END, PositionArea.Part.SPAN_INLINE_END))
                            .positionTryFallbacks(
                                PositionTry.flip(PositionTry.Flip.INLINE),
                                PositionTry.flip(PositionTry.Flip.BLOCK),
                                PositionTry.flip(PositionTry.Flip.BLOCK, PositionTry.Flip.INLINE))
                            .my(rem(0.375))
                            // Narrower than this, it moves to the other side of the name.
                            .minInlineSize(rem(16))
                            .maxInlineSize(rem(30))))
        // A small screen has no room beside a name, so the card is at its lower edge.
        .on(
            FRAME.below(rem(32)),
            small ->
                small.select(
                    ":scope > [popover]",
                    s ->
                        s.fixed()
                            .inset(CssLength.auto())
                            .insetInlineStart(rem(0.5))
                            .insetInlineEnd(rem(0.5))
                            .insetBlockEnd(rem(0.5))
                            .my(zero())
                            .inlineSize(CssLength.auto())
                            .maxInlineSize(CssLength.pct(100))))
        .on(
            Media.MOTION_SAFE,
            motion ->
                motion
                    .select(":scope > [popover]", s -> s.transition(Transition.overlayEntry()))
                    .select(":scope > [popover]:not(:popover-open)", closed)
                    .select(":scope > [popover]:popover-open", s -> s.startingStyle(closed)));
  }

  @Override
  public DocumentElement expand(DocumentContext context) {
    context.contributeScript(SCRIPT);
    return DocumentElement.of(div().children(symbols.stream().map(Symbols::card).toList()));
  }

  private static TagElement card(Symbol symbol) {
    var card = symbol.card();
    var element =
        div(
                p(span(card.kind()), text(" "), span(card.home())).attr("class", "head"),
                p(signature(card.signature())).attr("class", "signature"))
            .id(symbol.ref())
            .popover(PopoverMode.MANUAL)
            .role(Role.TOOLTIP)
            .onlyIf(card.isMistake(), e -> e.attr("class", "mistake"));
    if (!card.about().isEmpty()) {
      var about = p().attr("class", "about");
      for (var piece : card.about()) {
        about.child(piece.code() ? code(piece.content()) : text(piece.content()));
      }
      element.child(about);
    }
    return symbol.destination() == null
        ? element
        : element.child(p(symbol.destination()).attr("class", "destination"));
  }

  private static TagElement signature(String signature) {
    var code = code();
    var matcher = WORD.matcher(signature);
    var at = 0;
    while (matcher.find()) {
      code.child(text(signature.substring(at, matcher.start())));
      var kind =
          matcher.group("keyword") != null
              ? "keyword"
              : matcher.group("type") != null ? "type" : "meta";
      code.child(span(matcher.group()).attr("class", kind));
      at = matcher.end();
    }
    return code.child(text(signature.substring(at)));
  }
}
