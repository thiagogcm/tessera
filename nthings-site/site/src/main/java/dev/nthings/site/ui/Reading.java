package dev.nthings.site.ui;

import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.px;
import static dev.nthings.tessera.css.CssLength.rem;
import static dev.nthings.tessera.css.CssLength.zero;

import dev.nthings.site.design.Look;
import dev.nthings.tessera.components.Link;
import dev.nthings.tessera.core.AriaCurrent;
import dev.nthings.tessera.core.DocumentContent;
import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.css.*;
import dev.nthings.tessera.document.DocumentContext;
import dev.nthings.tessera.document.DocumentElement;
import dev.nthings.tessera.document.DocumentScope;
import java.util.List;
import org.jspecify.annotations.Nullable;

/// A page to read: the pages around it on one side, the text, and its contents on the other side.
/// In a narrow window the two lists fold above the text.
public record Reading(
    IntoElement title, @Nullable Index index, DocumentContent text, @Nullable IntoElement after)
    implements DocumentScope {

  /// The pages of one project, in reading order.
  public record Index(String label, List<Link> links, String current) {}

  private static final Container FRAME = Container.named("reading", Container.Type.INLINE_SIZE);

  @Override
  public String scopeName() {
    return "reading";
  }

  /// Shows the list of pages of a closed index, unless a narrow window folds it. This is not a
  /// style of the scope because Firefox ignores `::details-content` inside `@scope`.
  public static void document(ScopeStyle document) {
    document
        .select(
            "details.index::details-content", s -> s.contentVisible().blockSize(CssLength.auto()))
        .on(
            FRAME.below(rem(52)),
            narrow -> narrow.select("details.index:not([open])::details-content", s -> s.hidden()));
  }

  @Override
  public void configureScope(ScopeStyle scope) {
    scope
        .root(s ->
            s.container(FRAME)
                .px(CssLength.fluid(rem(1), CssLength.dvw(4), rem(3)))
                .pt(CssLength.fluid(rem(1.5), CssLength.dvw(4), rem(3))))
        .select(
            ":scope > .frame",
            s ->
                s.grid()
                    .gridColumns(TrackList.of(GridTrack.minmax(zero(), GridTrack.fr(1))))
                    .rowGap(rem(1.5))
                    .maxInlineSize(Look.PAGE)
                    .mx(CssLength.auto()))
        .select(":scope .text", s -> s.minInlineSize(zero()))
        .select(":scope .title", s -> s.mb(rem(2.25)).maxInlineSize(rem(46)))
        .select(":scope > .frame:not(.indexed) .text", s -> s.fontSize(rem(1.125)).lineHeight(1.65))
        .select(":scope .contents", s -> s.hidden())
        .select(
            ":scope .index > summary",
            s ->
                s.styles(Look.label())
                    .cursor(Cursor.POINTER)
                    .border(Border.solid(px(2), Look.RULE))
                    .px(rem(0.875))
                    .py(rem(0.625)))
        .select(":scope .index ul", s -> s.listStyleNone().styles(Look.label()).py(rem(0.5)))
        .select(
            ":scope .index a",
            s ->
                s.block()
                    .px(rem(0.75))
                    .py(rem(0.4375))
                    .textColor(Tokens.TEXT_MUTED)
                    .textDecorationNone()
                    .on(State.HOVER, h -> h.textColor(Tokens.TEXT_PRIMARY)))
        .select(
            ":scope .index a[aria-current]",
            s ->
                s.bg(Tokens.SURFACE_SUBTLE)
                    .textColor(Tokens.TEXT_PRIMARY)
                    .fontWeight(680)
                    .shadow(Shadow.inset(zero(), zero(), zero(), Look.SIGNAL_LINE).offsetX(px(3))))
        .on(
            FRAME.atLeast(rem(52)),
            medium ->
                medium
                    .select(
                        ":scope > .frame.indexed",
                        s ->
                            s.gridColumns(
                                    TrackList.of(
                                        rem(12.5), GridTrack.minmax(zero(), GridTrack.fr(1))))
                                .colGap(CssLength.fluid(rem(2), CssLength.cqi(4), rem(4))))
                    .select(
                        ":scope .index",
                        s ->
                            s.sticky()
                                .insetBlockStart(rem(5.5))
                                .selfStart()
                                .maxBlockSize(CssLength.dvh(100).minus(rem(6.5)))
                                .overflowY(Overflow.AUTO))
                    .select(":scope .index > summary", s -> s.hidden())
                    .select(":scope .index ul", s -> s.pt(zero())))
        .on(
            FRAME.atLeast(rem(68)),
            wide ->
                wide.select(
                        ":scope > .frame",
                        s ->
                            s.gridColumns(TrackList.of(GridTrack.minmax(zero(), rem(45)), rem(14)))
                                .justifyCenter()
                                .colGap(CssLength.fluid(rem(2), CssLength.cqi(4), rem(4))))
                    .select(
                        ":scope > .frame.indexed",
                        s ->
                            s.gridColumns(
                                TrackList.of(
                                    rem(12.5), GridTrack.minmax(zero(), GridTrack.fr(1)), rem(14))))
                    .select(
                        ":scope .contents",
                        s ->
                            s.block()
                                .sticky()
                                .insetBlockStart(rem(5.5))
                                .selfStart()
                                .maxBlockSize(CssLength.dvh(100).minus(rem(6.5)))
                                .overflowY(Overflow.AUTO)
                                .scrollbarWidthNone()));
  }

  @Override
  public DocumentElement expand(DocumentContext context) {
    var main =
        DocumentElement.of(div().attr("class", "text"))
            .children(div(title).attr("class", "title"), text);
    if (after != null) {
      main.child(after);
    }
    var frame = DocumentElement.of(div().attr("class", index == null ? "frame" : "frame indexed"));
    if (index != null) {
      var links = ul();
      for (var link : index.links()) {
        var item = a(link.href(), link.label());
        if (link.href().equals(index.current())) {
          item.ariaCurrent(AriaCurrent.PAGE);
        }
        links.child(li(item));
      }
      frame.child(
          details(summary(index.label()), nav(links).ariaLabel(index.label()))
              .attr("class", "index"));
    }
    return DocumentElement.of(div())
        .child(
            frame.children(
                main,
                DocumentElement.of(div().attr("class", "contents").attr("data-follow", ""))
                    .child(Contents.of())));
  }
}
