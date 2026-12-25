package dev.nthings.site.ui;

import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.em;
import static dev.nthings.tessera.css.CssLength.pct;
import static dev.nthings.tessera.css.CssLength.px;
import static dev.nthings.tessera.css.CssLength.rem;
import static dev.nthings.tessera.css.CssLength.zero;

import dev.nthings.site.design.Look;
import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.core.Scope;
import dev.nthings.tessera.core.SvgTag;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.core.TransitionKey;
import dev.nthings.tessera.core.ViewContext;
import dev.nthings.tessera.css.*;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

/// The front of the site: one package, NThings, wired to the parts it publishes. The light scheme
/// draws the schematic and the dark one the board, from the same routed wires.
public record Board(
    IntoElement marking, List<String> inputs, List<Part> parts, List<Part> pages, Pulse pulse)
    implements Scope {

  /// Something the package is wired to: a project, or a page of the site. `action` is a second
  /// link.
  public record Part(String name, String description, String path, @Nullable TagElement action) {}

  private static final Container FRAME = Container.named("board", Container.Type.INLINE_SIZE);

  // The routed drawing, in pixels. Rows of parts face the package across the fan of wires.
  private static final int FAN = 304;
  private static final int WIDTH = 400;
  private static final int PART = 124;
  private static final int PAGE = 80;
  private static final int GAP = 24;
  private static final int PIN = 16;
  private static final int PITCH = 8;

  /// The narrowest frame that fits the package beside its parts.
  private static final CssLength WIDE = rem(68);

  private static final Keyframes PULSE =
      Keyframes.named("board-pulse")
          .start(s -> s.strokeDashOffset(px(40)))
          .end(s -> s.strokeDashOffset(px(-900)));

  @Override
  public String scopeName() {
    return "board";
  }

  private int height() {
    return parts.size() * (PART + GAP) + PAGE;
  }

  /// A wire that leaves the package at `from`, bends at 45 degrees and runs level at `to`.
  private static String wire(int from, int bend, int to, int end) {
    var rise = Math.abs(to - from);
    return "M0 " + from + "H" + bend + "L" + (bend + rise) + " " + to + "H" + end;
  }

  private TagElement routing() {
    var drawing = Svg.drawing(FAN + WIDTH, height()).ariaHidden(true).attr("class", "routing");
    var pins = parts.size() * 4 + pages.size() * 2;
    var first = height() / 2 - (pins - 1) * PIN / 2;
    var pin = 0;
    for (var i = 0; i < parts.size(); i++) {
      var middle = i * (PART + GAP) + PART / 2;
      var bus = el(SvgTag.G).attr("class", "bus").attr("data-net", "" + i);
      for (var wire = 0; wire < 4; wire++, pin++) {
        var from = first + pin * PIN;
        var to = middle + (2 * wire - 3) * PITCH / 2;
        wire(bus, wire(from, 48 + 32 * Math.abs(1 - i), to, FAN), from, FAN, to);
      }
      drawing.child(bus);
    }
    // The last page sits beside the first one, so its wires pass above that one and drop in.
    var row = parts.size() * (PART + GAP);
    for (var i = pages.size() - 1; i >= 0; i--) {
      var bus = el(SvgTag.G).attr("class", "bus").attr("data-net", "" + (parts.size() + i));
      for (var wire = 0; wire < 2; wire++, pin++) {
        var from = first + pin * PIN;
        if (i > 0) {
          var to = row - 18 + wire * PITCH;
          var drop = FAN + WIDTH / 2 + GAP / 2 + 48 - wire * PITCH;
          var level = wire(from, 48, to, drop - (row - to - 4));
          wire(bus, level + "L" + drop + " " + (row - 4) + "V" + row, from, drop, row);
        } else {
          var to = row + PAGE / 2 + (2 * wire - 1) * PITCH / 2;
          wire(bus, wire(from, 48, to, FAN), from, FAN, to);
        }
      }
      drawing.child(bus);
    }
    return drawing;
  }

  private static void wire(TagElement bus, String data, int from, int endX, int endY) {
    var level = endY != 0 && endX == FAN;
    bus.children(
        Svg.path(data).attr("class", "glow"),
        Svg.path(data).attr("class", "wire"),
        Svg.rect(0, from - 3, 10, 6).attr("class", "pad"),
        level
            ? Svg.rect(endX - 8, endY - 2.5, 10, 5).attr("class", "pad")
            : Svg.rect(endX - 2.5, endY - 8, 5, 10).attr("class", "pad"));
  }

  /// The branch of the rail that feeds a part while the parts are stacked.
  private static TagElement branch() {
    return Svg.drawing(40, 72)
        .ariaHidden(true)
        .attr("class", "branch")
        .children(
            Svg.path("M9 0V24L25 40H40").attr("class", "glow"),
            Svg.path("M9 0V24L25 40H40").attr("class", "wire"),
            Svg.rect(32, 37.5, 10, 5).attr("class", "pad"));
  }

  private static TagElement part(Part part, int net, String kind) {
    var name = h2(a(part.path(), part.name()));
    if (kind.equals("part")) {
      name.transitionKey(TransitionKey.of("part-" + part.name()));
    }
    var body = div(name, p(part.description())).attr("class", "body");
    if (part.action() != null) {
      body.child(part.action().attr("class", "action"));
    }
    return li(branch(), body).attr("class", kind).attr("data-net", "" + net);
  }

  @Override
  public TagElement expand(ViewContext context) {
    var list = ol().attr("class", "parts");
    var net = new ArrayList<TagElement>();
    parts.forEach(part -> net.add(part(part, net.size(), "part")));
    pages.forEach(page -> net.add(part(page, net.size(), "part page")));
    list.children(net);
    return section(
            div(
                    div(
                            div().attr("class", "key"),
                            h1("NThings"),
                            marking,
                            ul().ariaLabel("Works on").children(inputs.stream().map(t -> li(t))),
                            div(pulse).attr("class", "pulse"))
                        .attr("class", "package"),
                    routing(),
                    list)
                .attr("class", "frame"))
        .ariaLabel("NThings");
  }

  @Override
  public void configureScope(ScopeStyle scope) {
    scope
        .root(s ->
            s.container(FRAME)
                .relative()
                .overflow(Overflow.CLIP)
                .px(CssLength.fluid(rem(1), CssLength.dvw(4), rem(3)))
                .py(CssLength.fluid(rem(2), CssLength.dvw(5), rem(4.5)))
                .styles(Look.grid())
                .borderBlockEnd(Border.solid(px(2), Look.RULE)))
        .select(":scope > .frame", s -> s.relative().maxInlineSize(Look.PAGE).mx(CssLength.auto()))
        .select(
            ":scope .package",
            s ->
                s.relative()
                    .flex()
                    .flexCol()
                    .justifyEnd()
                    .bg(Look.PACKAGE)
                    .border(Border.solid(px(2), Look.PACKAGE_EDGE))
                    .p(CssLength.fluid(rem(1.25), CssLength.cqi(3), rem(2.25)))
                    .pt(rem(5)))
        .select(
            ":scope .key",
            s ->
                s.absolute()
                    .insetBlockStart(rem(1.25))
                    .insetInlineStart(rem(1.25))
                    .inlineSize(rem(1))
                    .blockSize(rem(1))
                    .rounded(Tokens.RADIUS_FULL)
                    .border(Border.solid(px(2), Look.PACKAGE_EDGE)))
        .select(
            ":scope h1",
            s ->
                s.fontSize(CssLength.fluid(rem(3.25), CssLength.cqi(14), rem(6.25)))
                    .fontStretch(125)
                    .fontWeight(760)
                    .letterSpacing(em(-0.045))
                    .lineHeight(0.95))
        .select(
            ":scope .package > ul",
            s -> s.listStyleNone().mt(rem(2)).flex().flexCol().gap(rem(0.5)))
        .select(
            ":scope .package > ul > li",
            s -> s.relative().styles(Look.label()).textColor(Tokens.TEXT_MUTED))
        // The input pins sit on the package's edge and their wires leave the page.
        .select(
            ":scope .package > ul > li::before",
            s ->
                s.content(CssContent.empty())
                    .absolute()
                    .insetBlockStart(CssLength.lh(0.5))
                    .insetInlineStart(CssLength.fluid(rem(-2.25), CssLength.cqi(-3), rem(-1.25)))
                    .inlineSize(CssLength.dvw(50))
                    .blockSize(px(6))
                    .translate(Translation.of(pct(-100), pct(-50)))
                    .backgroundImage(
                        CssImage.linearGradient(
                            270,
                            new CssImage.Stop(Look.PAD, px(10)),
                            new CssImage.Stop(CssColor.transparent(), px(10)),
                            new CssImage.Stop(CssColor.transparent(), pct(100))),
                        CssImage.linearGradient(
                            0,
                            new CssImage.Stop(CssColor.transparent(), px(2)),
                            new CssImage.Stop(Look.TRACE, px(2)),
                            new CssImage.Stop(Look.TRACE, px(4)),
                            new CssImage.Stop(CssColor.transparent(), px(4)))))
        .select(":scope .pulse", s -> s.mt(rem(2)))
        .select(":scope .routing", s -> s.hidden())
        .select(":scope .wire", s -> s.stroke(Look.TRACE).strokeWidth(px(2)))
        .select(":scope .pad", s -> s.fill(Look.PAD))
        .select(
            ":scope .glow",
            s ->
                s.stroke(Look.SIGNAL)
                    .strokeWidth(px(7))
                    .opacity(0)
                    .strokeDashes(px(40), px(900))
                    .strokeDashOffset(px(40)))
        .select(":scope .parts", s -> s.listStyleNone().mt(rem(0)))
        .select(":scope .part", s -> s.relative().ps(px(40)).ms(px(16)).pt(rem(1)))
        .select(
            ":scope .part:not(:last-child)::before",
            s ->
                s.content(CssContent.empty())
                    .absolute()
                    .insetBlockStart(zero())
                    .insetBlockEnd(zero())
                    .insetInlineStart(px(8))
                    .inlineSize(px(2))
                    .bg(Look.TRACE))
        .select(
            ":scope .branch", s -> s.absolute().insetBlockStart(zero()).insetInlineStart(zero()))
        .select(
            ":scope .body",
            s ->
                s.relative()
                    .bg(Look.PACKAGE)
                    .border(Border.solid(px(2), Look.PACKAGE_EDGE))
                    .px(rem(1.125))
                    .py(rem(0.875))
                    .transition(Transition.controlFeedback().properties(Animatable.BORDER_COLOR)))
        .select(
            ":scope .body p",
            s ->
                s.mt(rem(0.25))
                    .fontSize(Tokens.FONT_SIZE_SM)
                    .lineHeight(1.4)
                    .textColor(Tokens.TEXT_MUTED)
                    .textWrap(TextWrap.PRETTY))
        .select(":scope h2", s -> s.fontSize(rem(1.3125)))
        .select(":scope h2 a", s -> s.textColor(Tokens.TEXT_PRIMARY).textDecorationNone())
        .select(
            ":scope .action",
            s ->
                s.relative()
                    .zIndex(1)
                    .inlineBlock()
                    .mt(rem(0.75))
                    .styles(Look.label())
                    .px(rem(0.625))
                    .py(rem(0.4375))
                    .textColor(Tokens.TEXT_PRIMARY)
                    .textDecorationNone()
                    .border(Border.solid(px(2), Look.SIGNAL_LINE))
                    .on(State.HOVER, h -> h.bg(Look.SIGNAL).textColor(Look.SIGNAL_INK)))
        // The whole part is the target of its link.
        .select(":scope h2 a::after", s -> s.content(CssContent.empty()).absolute().inset(px(-2)))
        .select(":scope .body:has(a:hover, a:focus-visible)", s -> s.borderColor(Look.SIGNAL))
        .select(
            ":scope .part:has(a:hover, a:focus-visible) .glow",
            s -> s.opacity(1).strokeDashes(px(900), zero()))
        .on(FRAME.atLeast(WIDE), wide -> wide(wide));
    for (var net = 0; net < parts.size() + pages.size(); net++) {
      var on = ":scope:has(.part[data-net=\"" + net + "\"] a:is(:hover, :focus-visible))";
      scope.select(
          on + " .bus[data-net=\"" + net + "\"] .glow",
          s -> s.opacity(1).strokeDashes(px(900), zero()));
    }
  }

  private void wide(ScopeStyle scope) {
    scope
        .select(
            ":scope > .frame",
            s ->
                s.grid()
                    .gridColumns(TrackList.of(GridTrack.fr(1), px(FAN), px(WIDTH)))
                    .minBlockSize(px(height())))
        .select(":scope .package", s -> s.gridColumn(GridPlacement.at(1)))
        .select(
            ":scope .pulse",
            s ->
                s.absolute()
                    .m(zero())
                    .insetBlockStart(rem(1.125))
                    .insetInlineStart(rem(3.75))
                    .insetInlineEnd(rem(2.25)))
        .select(
            ":scope .routing",
            s -> s.block().absolute().insetInlineEnd(zero()).insetBlockStart(zero()))
        .select(
            ":scope .routing .glow",
            s ->
                s.on(
                    Media.MOTION_SAFE,
                    m ->
                        m.opacity(1)
                            .animation(
                                Animation.of(PULSE, CssDuration.ms(2400), Easing.easeOut()))))
        .select(":scope .branch, :scope .part::before", s -> s.hidden())
        .select(
            ":scope .parts",
            s ->
                s.gridColumn(GridPlacement.at(3))
                    .grid()
                    .gridColumns(TrackList.equal(2))
                    .gridRows(TrackList.of(GridTrack.repeat(parts.size(), px(PART)), px(PAGE)))
                    .gap(px(GAP)))
        .select(":scope .part", s -> s.p(zero()).m(zero()).colSpan(2))
        .select(
            ":scope .action",
            s -> s.absolute().m(zero()).insetBlockStart(rem(0.5)).insetInlineEnd(rem(0.5)))
        .select(":scope .part.page", s -> s.colSpan(1))
        .select(
            ":scope .body",
            s -> s.blockSize(pct(100)).flex().flexCol().justifyCenter().overflow(Overflow.CLIP));
  }
}
