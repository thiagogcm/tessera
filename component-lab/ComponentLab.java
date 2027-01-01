import module java.base;
import module dev.nthings.tessera.compiler;

import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.*;
import static dev.nthings.tessera.css.CssColor.hex;
import static dev.nthings.tessera.css.CssDuration.ms;
import static dev.nthings.tessera.css.Transform.translateY;

public class ComponentLab {
  static final CssColor muted = hex("#aeaeb3"), well = hex("#1f1f1f");
  static final FontStack sans = FontStack.of(FontStack.named("Inter"), FontStack.Generic.SYSTEM_UI);
  static final Group deny = Group.named("deny"), allow = Group.named("allow");
  static final ElementRef denied = ElementRef.page("denied"), allowed = ElementRef.page("allowed");

  static TagElement row(Content... items) {
    return div().children(items).flex().itemsCenter();
  }

  static TagElement column(Content... items) {
    return div().children(items).flex().flexCol();
  }

  // affectUI, Thinking Loader, Clean. The offsets are percentages of the demo loop.
  record Phase(String label, int start, int width) {}
  static final List<Phase> phases = List.of(
      new Phase("Thinking", 0, 95), new Phase("Searching the web", 17, 156),
      new Phase("Reading 12 sources", 34, 161), new Phase("Comparing pricing", 51, 156),
      new Phase("Writing response", 67, 146), new Phase("Thought for 10s", 83, 138));

  static Animation loop(Keyframes frames) {
    return Animation.of(frames, ms(12000), Easing.easeInOut()).infinite();
  }

  static TagElement indicator() {
    var pulse = Keyframes.named("ray").start(s -> s.opacity(1)).end(s -> s.opacity(.12));
    var rays = Icon.stroked(16, 16, 1.55).textColor(hex("#5994ff")).absolute();
    for (int i = 0; i < 8; ++i) {
      double x = Math.sin(i * Math.PI / 4), y = -Math.cos(i * Math.PI / 4);
      rays.child(Icon.line(8 + x * 3, 8 + y * 3, 8 + x * 6, 8 + y * 6)
          .opacity(.45).animation(Animation.of(pulse, ms(800), Easing.linear())
              .delay(ms(100 * i)).infinite()));
    }
    rays.animation(loop(Keyframes.named("busy").start(s -> s.opacity(1))
        .at(83, s -> s.opacity(1)).at(85, s -> s.opacity(0))
        .at(98, s -> s.opacity(0)).end(s -> s.opacity(1))));
    var tick = Icon.stroked(16, Icon.path("M5 12l4 4L19 6"))
        .absolute().opacity(0).textColor(hex("#16a574"))
        .animation(loop(Keyframes.named("done").start(s -> s.opacity(0))
            .at(83, s -> s.opacity(0)).at(85, s -> s.opacity(1))
            .at(98, s -> s.opacity(1)).end(s -> s.opacity(0))));
    return div(rays, tick).relative().inlineSize(px(16)).blockSize(px(16));
  }

  static TagElement rollingLabel(Phase phase, int until) {
    var label = span().absolute().letterSpacing(px(-.16)).whiteSpace(WhiteSpace.PRE);
    var shine = Keyframes.named("shine").start(s -> s.opacity(1))
        .at(16, s -> s.opacity(.35)).at(32, s -> s.opacity(1)).end(s -> s.opacity(1));
    for (int i = 0; i < phase.label.length(); ++i) {
      var letter = span(phase.label.substring(i, i + 1));
      if (until < 100) letter.animation(Animation.of(shine, ms(1800), Easing.linear())
          .delay(ms(44 * i)).infinite());
      label.child(letter);
    }
    StyleBlock shown = s -> s.opacity(1).transform(translateY(zero()));
    StyleBlock below = s -> s.opacity(0).transform(translateY(px(16)));
    StyleBlock above = s -> s.opacity(0).transform(translateY(px(-16)));
    var roll = Keyframes.named("roll-" + phase.start).start(below)
        .at(phase.start, below).at(phase.start + 3, shown)
        .at(until - 1, shown).at(until, above).end(above);
    return label.opacity(phase.start == 0 ? 1 : 0).animation(loop(roll));
  }

  static TagElement thinkingLoader() {
    var text = div().relative().flexGrow(1).blockSize(px(20)).overflow(Overflow.HIDDEN);
    var width = Keyframes.named("pill");
    for (int i = 0; i < phases.size(); ++i) {
      var current = phases.get(i);
      int end = i + 1 == phases.size() ? 100 : phases.get(i + 1).start;
      text.child(rollingLabel(current, end));
      StyleBlock size = s -> s.inlineSize(px(current.width));
      width = width.at(current.start + 3, size).at(end - 1, size);
    }
    width = width.start(s -> s.inlineSize(px(138))).end(s -> s.inlineSize(px(138)));
    var pill = row(indicator(), text).selfStart().gap(px(6)).px(px(8))
        .blockSize(px(32)).inlineSize(px(95)).rounded(px(8)).bg(CssColor.white())
        .textColor(hex("#626262")).fontWeight(500).animation(loop(width))
        .shadow(Shadow.ring(px(.5), CssColor.srgb(0, .06)),
            Shadow.drop(px(1), px(2), CssColor.srgb(0, .05)))
        .role(Role.IMG).ariaLabel("Thinking, searching, reading, comparing and writing a response");
    var prompt = div("Which CRM fits a 10-person sales team best?").letterSpacing(px(.14))
        .selfEnd().px(px(12)).py(px(8)).bg(hex("#efefef")).rounded(px(10));
    return column(prompt, pill).gap(px(18)).inlineSize(pct(100)).maxInlineSize(px(420))
        .fontSize(px(13)).lineHeight(px(20)).textColor(well);
  }

  // UI Stacks, Approval request, Standard. Each choice targets an enclosing group.
  static TagElement decision(boolean yes) {
    var choice = yes ? a(allowed, "Allow once") : a(denied, "Deny");
    return choice.textDecorationNone().fontSize(px(13)).lineHeight(px(19)).fontWeight(500)
        .rounded(px(100)).px(px(13)).py(px(6))
        .backgroundImage(CssImage.linearGradient(180,
            new CssImage.Stop(hex(yes ? "#f5f5f6" : "#303030"), pct(0)),
            new CssImage.Stop(hex(yes ? "#d5d5d9" : "#373737"), pct(100))))
        .textColor(hex(yes ? "#101010" : "#ededed"))
        .border(Border.solid(px(1), hex(yes ? "#dfdfe2" : "#565656")))
        .on(State.HOVER, s -> s.backgroundImage(CssImage.none()).bg(hex(yes ? "#ffffff" : "#444444")))
        .on(State.ACTIVE, s -> s.transform(Transform.scale(.97)));
  }

  static TagElement result(boolean yes) {
    var mark = Icon.stroked(14, Icon.path(yes ? "M5 12l4 4L19 6" : "M6 6L18 18M18 6L6 18"));
    var badge = row(mark, span(yes ? "Allowed once" : "Denied"))
        .gap(px(9)).rounded(px(100)).px(px(13)).py(px(7))
        .fontSize(px(13)).lineHeight(px(19)).fontWeight(500)
        .textColor(yes ? hex("#9ff2c6") : muted).bg(hex(yes ? "#39443e" : "#333333"))
        .animation(Animation.of(Keyframes.SCALE_IN, ms(240), Easing.easeOut()));
    var wrapper = div(badge).hidden().mt(px(3))
        .on((yes ? allow : deny).state(State.TARGET), s -> s.flex());
    return yes ? wrapper.justifyEnd() : wrapper;
  }

  // A short digit strip avoids 540 individual labels for the nine-minute clock.
  static TagElement digit(String sequence, int period, int repetitions, String name) {
    var strip = div();
    var steps = Keyframes.named(name);
    for (int i = 0; i < sequence.length(); ++i) {
      strip.child(div(sequence.substring(i, i + 1)));
      int offset = -18 * i;
      StyleBlock place = s -> s.transform(translateY(px(offset)));
      double begin = i == 0 ? 0 : 100.0 * (1 + (i - 1) * period) / (period * sequence.length());
      steps = steps.at(begin, place);
    }
    // The tens strip ends on 1 at 0:10, then holds 0 from 0:09 through 0:01.
    if (period == 10) steps = steps.at(85, s -> s.transform(translateY(zero())));
    strip.animation(Animation.of(steps.end(s -> s.transform(translateY(zero()))),
        ms(1000 * period * sequence.length()), Easing.steps(1)).repeat(repetitions));
    return div(strip).blockSize(px(18)).overflow(Overflow.HIDDEN);
  }

  static TagElement actions() {
    var clock = Icon.stroked(14, 24, 1.5, Icon.circle(12, 14, 8), Icon.path("M10 2h4M12 14l3-3"));
    var timer = row(clock, span("9-minute demo").on(Media.MOTION_SAFE, s -> s.hidden()),
        row(span("Expires in "), row(digit("9876543210", 60, 1, "minutes"), span(":"),
        digit("054321", 10, 9, "tens"), digit("0987654321", 1, 54, "units")).tabularNums().ariaHidden(true)).hidden().on(Media.MOTION_SAFE, s -> s.flex()))
        .gap(px(4)).fontSize(px(12)).lineHeight(px(18)).textColor(muted);
    var controls = column(timer, row(decision(false), decision(true)).justifyBetween())
        .gap(px(14)).mt(px(1));
    var timeout = Keyframes.named("timeout").start(s -> s.visibility(Visibility.VISIBLE))
        .end(s -> s.visibility(Visibility.HIDDEN).blockSize(zero()).overflow(Overflow.CLIP));
    var show = Keyframes.named("expiry").start(s -> s.opacity(0).blockSize(zero()))
        .end(s -> s.opacity(1).blockSize(px(21)));
    controls.animation(Animation.of(timeout, ms(540000), Easing.steps(1)).fill(Animation.Fill.FORWARDS));
    var expired = div("Expired").textColor(muted).opacity(0).blockSize(zero()).overflow(Overflow.HIDDEN)
        .animation(Animation.of(show, ms(1), Easing.linear()).delay(ms(540000)).fill(Animation.Fill.FORWARDS));
    return div(controls, expired)
        .on(allow.state(State.TARGET), s -> s.hidden())
        .on(deny.state(State.TARGET), s -> s.hidden());
  }

  static TagElement approvalRequest() {
    var bank = Icon.stroked(18, 24, 1.45, Icon.path(
        "M3 7L12 2L21 7V8H3ZM5 11V19M10 11V19M14 11V19M19 11V19M3 22H21"));
    var title = column(div("Ledger agent · Stacks Books").fontSize(px(12)).lineHeight(px(18))
        .textColor(muted), div("Pay 3 vendor invoices").fontSize(px(16)).lineHeight(px(22)))
        .fontWeight(500).gap(px(2)).pt(px(2)).flexGrow(1);
    var risk = row(Icon.stroked(15, 24, 1.5, Icon.path("M12 3L22 21H2ZM12 10V14M12 17V17.2")),
        span("High risk")).gap(px(6)).px(px(10)).py(px(4)).rounded(px(100))
        .fontSize(px(13)).lineHeight(px(18)).textColor(hex("#f79090")).bg(hex("#493333"));
    var heading = row(row(bank).justifyCenter().rounded(px(14)).bg(well).selfStart()
        .inlineSize(px(37)).blockSize(px(37)), title, risk).gap(px(11)).flexWrap();
    var warning = row(Icon.stroked(15, 24, 1.5, Icon.circle(12, 12, 10), Icon.path("M12 8V12M12 16V16.2")),
        span("Sent payments can't be pulled back.")).gap(px(9)).px(px(14)).py(px(11))
        .rounded(px(14)).bg(hex("#493333")).textColor(hex("#f79090"));
    var facts = dl().m(zero()).flex().flexCol().gap(px(9)).bg(well).rounded(px(18)).p(px(14));
    for (var pair : List.of(List.of("Tool", "payments.create"), List.of("Amount", "$4,860.00"),
        List.of("From", "Operating ••4021"), List.of("Payees", "Costco, FedEx Office +1"))) {
      var value = dd(pair.get(1)).m(zero()).overflowWrapAnywhere();
      if (pair.get(0).equals("Tool")) value.fontFamily(FontStack.Generic.MONOSPACE).fontSize(px(13));
      facts.child(row(dt(pair.get(0)).textColor(muted).inlineSize(pct(29)).flexShrink(0), value));
    }
    return column(heading, div("Pays three October invoices on Nov 20, 2026.")
        .textColor(muted).fontSize(px(15)).lineHeight(px(24)), warning, facts,
        actions(), result(false), result(true))
        .gap(px(11)).p(px(19)).rounded(px(20)).bg(hex("#292929")).textColor(hex("#ededed"))
        .fontSize(px(14)).lineHeight(px(21)).shadow(Shadow.ring(px(1), hex("#404040")))
        .id(allowed).group(allow);
  }

  public static void main(String[] args) throws IOException {
    var top = row(thinkingLoader()).justifyCenter().p(px(24)).minBlockSize(px(260)).bg(hex("#fafafa"));
    var panel = div(approvalRequest()).id(denied).group(deny).inlineSize(pct(100)).maxInlineSize(px(442));
    var bottom = row(panel).justifyCenter().p(px(18)).minBlockSize(px(488)).bg(hex("#1b1b1b"));
    var page = PageDocument.of("Thinking Loader and Approval Request · Tessera",
        Elements.main(top, bottom).fontFamily(sans).bg(hex("#1b1b1b")).minBlockSize(dvh(100)));
    var inter = FontFace.of("Inter", Asset.file("/inter.woff2", Path.of("inter.woff2"))).withWeight(100, 900);
    Files.writeString(Path.of("index.html"), Compiler.forPage().compile(page, inter).html());
  }
}
