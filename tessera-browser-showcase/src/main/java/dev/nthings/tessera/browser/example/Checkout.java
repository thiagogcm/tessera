package dev.nthings.tessera.browser.example;

import static dev.nthings.tessera.core.Elements.a;
import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.core.Elements.h2;
import static dev.nthings.tessera.core.Elements.h3;
import static dev.nthings.tessera.core.Elements.p;
import static dev.nthings.tessera.core.Elements.small;
import static dev.nthings.tessera.core.Elements.span;
import static dev.nthings.tessera.core.Elements.strong;
import static dev.nthings.tessera.css.CssColor.srgb;
import static dev.nthings.tessera.css.CssLength.pct;
import static dev.nthings.tessera.css.CssLength.px;

import dev.nthings.tessera.core.AriaCurrent;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.css.Border;
import dev.nthings.tessera.css.CssColor;
import dev.nthings.tessera.css.FontStack;
import dev.nthings.tessera.css.GridTrack;
import dev.nthings.tessera.css.State;
import dev.nthings.tessera.css.TrackList;
import dev.nthings.tessera.visualization.Interval;
import dev.nthings.tessera.visualization.IntervalSeries;
import dev.nthings.tessera.visualization.TimeWindow;
import java.util.List;

/// Portable fixture and presentation shared by the document and each live instance.
final class Checkout {
  enum Service {
    CHECKOUT("Checkout", 0x65e2cf),
    STOCK("Stock", 0xffc275),
    PAYMENT("Payment", 0xbbaaff);
    final String name;
    final CssColor color;

    Service(String name, int rgb) {
      this.name = name;
      color = srgb(rgb);
    }
  }

  record Span(String name, Service service, String parent, String note, ElementRef detail) {}

  static final TimeWindow FULL = new TimeWindow(0, 160);
  final IntervalSeries<Span> trace =
      new IntervalSeries<>(
          List.of(
              call(
                  "request",
                  0,
                  160,
                  Service.CHECKOUT,
                  "POST /checkout",
                  "",
                  "Nested calls overlap. Adding their durations would count the same time twice."),
              call(
                  "reserve",
                  4,
                  51,
                  Service.CHECKOUT,
                  "Reserve inventory",
                  "request",
                  "Checkout waited 47 ms for stock."),
              call(
                  "stock",
                  6,
                  50,
                  Service.STOCK,
                  "POST /reserve",
                  "reserve",
                  "Stock spent 32 of its 44 ms waiting on a lock."),
              call(
                  "lock",
                  7,
                  39,
                  Service.STOCK,
                  "SELECT FOR UPDATE",
                  "stock",
                  "The lock accounts for one fifth of checkout."),
              call(
                  "charge",
                  56,
                  150,
                  Service.CHECKOUT,
                  "Charge customer",
                  "request",
                  "Payment was the longer of the two outgoing calls."),
              call(
                  "payment",
                  58,
                  149,
                  Service.PAYMENT,
                  "POST /charge",
                  "charge",
                  "The payment server spent 9 ms outside authorization."),
              call(
                  "bank",
                  60,
                  142,
                  Service.PAYMENT,
                  "Authorize card",
                  "payment",
                  "Bank authorization took just over half of checkout.")));

  private static Interval<Span> call(
      String key, long start, long end, Service service, String name, String parent, String note) {
    return new Interval<>(
        key, start, end, new Span(name, service, parent, note, ElementRef.scoped("detail-" + key)));
  }

  TagElement panel() {
    return Elements.section()
        .ariaLabel("Request timing")
        .maxInlineSize(px(940))
        .mx(dev.nthings.tessera.css.CssLength.auto())
        .fontFamily(FontStack.Generic.SYSTEM_UI)
        .tabularNums()
        .bg(srgb(0x101c2b))
        .textColor(srgb(0xf3f8ff))
        .rounded(px(18))
        .p(px(18))
        .child(
            small("TRACE  /  01     ·     7 SPANS")
                .textColor(Service.CHECKOUT.color)
                .fontWeight(700))
        .child(h2("POST /checkout · 160 ms").my(px(8)));
  }

  TagElement rows(TimeWindow window, String selected, boolean longest) {
    var list = div().ariaLabel("Span durations").role(dev.nthings.tessera.core.Role.LIST);
    var rows = trace.rows().stream();
    if (longest) {
      rows =
          rows.sorted(
              java.util.Comparator.comparingLong((Interval<Span> row) -> row.duration())
                  .reversed());
    }
    rows.forEach(row -> list.child(lane(row, window, row.key().equals(selected)).key(row.key())));
    return list;
  }

  private TagElement lane(Interval<Span> row, TimeWindow window, boolean selected) {
    var span = row.value();
    var color = span.service().color;
    var bar = span().ariaHidden(true).block().bg(srgb(0x293a50)).rounded(px(4)).blockSize(px(10));
    window
        .clip(row)
        .ifPresent(mark ->
            bar.child(
                span()
                    .block()
                    .bg(color)
                    .rounded(px(4))
                    .blockSize(px(10))
                    .borderBlockStart(Border.hairline(color))
                    .live(
                        s -> s.ms(pct(mark.offset() * 100)).inlineSize(pct(mark.length() * 100)))));
    var link =
        a(span.detail())
            .id(ElementRef.scoped("row-" + row.key()))
            .grid()
            .gridColumns(TrackList.of(pct(35), GridTrack.fr(1), px(64)))
            .itemsCenter()
            .gap(px(8))
            .py(px(10))
            .px(px(6))
            .rounded(px(8))
            .textDecorationNone()
            .textColor(srgb(0xf3f8ff))
            .on(State.HOVER, s -> s.bg(srgb(0x20344e)))
            .on(State.FOCUS_VISIBLE, s -> s.outline(Border.solid(px(2), color)))
            .on(State.CURRENT, s -> s.bg(srgb(0x253953)).outline(Border.hairline(color)))
            .child(
                span(
                    strong(span.name()).block().overflowWrapAnywhere(),
                    small(span.service().name + " · " + row.start() + "–" + row.end() + " ms")
                        .textColor(color)))
            .child(bar)
            .child(strong(row.duration() + " ms").justifySelfEnd());
    if (selected) {
      link.ariaCurrent(AriaCurrent.TRUE);
    }
    return div(link).role(dev.nthings.tessera.core.Role.LISTITEM);
  }

  TagElement detail(Interval<Span> row) {
    var span = row.value();
    var card =
        div(
                h3(span.name() + " · " + row.duration() + " ms")
                    .my(px(4))
                    .textColor(span.service().color),
                p(span.note()).my(px(6)))
            .p(px(12));
    trace
        .find(span.parent())
        .ifPresent(parent ->
            card.child(
                a(parent.value().detail(), "Parent · " + parent.value().name())
                    .textColor(srgb(0xe1ebff))));
    return card;
  }
}
