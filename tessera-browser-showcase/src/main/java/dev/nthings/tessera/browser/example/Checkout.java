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
import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.core.Role;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.css.Border;
import dev.nthings.tessera.css.Container;
import dev.nthings.tessera.css.CssColor;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.FontStack;
import dev.nthings.tessera.css.GridPlacement;
import dev.nthings.tessera.css.GridTrack;
import dev.nthings.tessera.css.Media;
import dev.nthings.tessera.css.State;
import dev.nthings.tessera.css.TrackList;
import dev.nthings.tessera.visualization.Interval;
import dev.nthings.tessera.visualization.IntervalSeries;
import dev.nthings.tessera.visualization.TimeWindow;
import java.util.Comparator;
import java.util.List;
import java.util.function.BiFunction;

/// Portable fixture and presentation shared by the document and each live instance.
final class Checkout {
  private static final Container CHART = Container.named("trace", Container.Type.INLINE_SIZE);
  private static final TrackList COLUMNS = TrackList.of(pct(35), GridTrack.fr(1), px(64));

  private final String context;

  Checkout(String host) {
    context =
        switch (host) {
          case "first" -> " · first range";
          case "second" -> " · second range";
          default -> "";
        };
  }

  String label(String name) {
    return name + context;
  }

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
        .ariaLabel(label("Request timing"))
        .container(CHART)
        .maxInlineSize(px(940))
        .mx(CssLength.auto())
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

  // Each cross-service parent edge is one call. The client and server intervals
  // are two observations of that call. Counts always refer to the complete trace.
  TagElement services(String selected) {
    var active = trace.find(selected).map(row -> row.value().service());
    var links =
        Elements.nav()
            .ariaLabel(label("Calls in this trace"))
            .flex()
            .flexWrap()
            .gap(px(8))
            .my(px(12));
    for (var service : Service.values()) {
      var entries =
          trace.rows().stream()
              .filter(row -> row.value().service() == service)
              .filter(row ->
                  trace
                      .find(row.value().parent())
                      .map(parent -> parent.value().service() != service)
                      .orElse(true))
              .toList();
      if (entries.isEmpty()) {
        continue;
      }
      var first = entries.getFirst().value();
      var origin =
          trace
              .find(first.parent())
              .map(parent -> parent.value().service().name + " → ")
              .orElse("");
      var link =
          a(first.detail(), origin + service.name + " · " + entries.size())
              .rounded(px(8))
              .p(px(8))
              .border(Border.hairline(service.color))
              .textColor(service.color)
              .on(
                  State.CURRENT,
                  s -> s.bg(service.color).textColor(srgb(0x101c2b)).fontWeight(700));
      if (active.filter(service::equals).isPresent()) {
        link.ariaCurrent(AriaCurrent.TRUE);
      }
      links.child(link);
    }
    return links;
  }

  TagElement rows(
      TimeWindow window,
      String selected,
      String highlight,
      boolean longest,
      BiFunction<String, TagElement, IntoElement> bind) {
    var list = div().ariaLabel(label("Span durations")).role(Role.LIST);
    var rows = trace.rows().stream();
    if (longest) {
      rows =
          rows.sorted(Comparator.comparingLong((Interval<Span> row) -> row.duration()).reversed());
    }
    var active = trace.find(highlight).map(row -> row.value().service());
    rows.forEach(row ->
        list.child(
            div(bind.apply(
                    row.key(),
                    lane(
                        row,
                        window,
                        row.key().equals(selected),
                        active.filter(service -> service == row.value().service()).isPresent())))
                .role(Role.LISTITEM)
                .key(row.key())));
    var scale =
        small()
            .ariaHidden(true)
            .grid()
            .gridColumns(COLUMNS)
            .gap(px(8))
            .px(px(6))
            .mt(px(16))
            .textColor(srgb(0xc0cee0))
            .on(CHART.below(px(540)), s -> s.block())
            .child(span("Span").on(CHART.below(px(540)), s -> s.hidden()))
            .child(
                span()
                    .flex()
                    .justifyBetween()
                    .children(
                        window.ticks(2, n -> n + " ms").stream()
                            .map(tick -> span(tick.label()))
                            .toList()))
            .child(span("Elapsed").justifySelfEnd().on(CHART.below(px(540)), s -> s.hidden()));
    return div(scale, list);
  }

  private TagElement lane(
      Interval<Span> row, TimeWindow window, boolean selected, boolean related) {
    var span = row.value();
    var color = span.service().color;
    var bar =
        span()
            .on(
                CHART.below(px(540)),
                s -> s.gridRow(GridPlacement.at(2)).gridColumn(GridPlacement.between(1, -1)))
            .ariaHidden(true)
            .block()
            .bg(srgb(0x293a50))
            .rounded(px(4))
            .blockSize(px(10));
    window
        .clip(row)
        .ifPresent(mark ->
            bar.child(
                span()
                    .block()
                    .bg(color)
                    .rounded(px(4))
                    .blockSize(px(10))
                    .on(Media.FORCED_COLORS, s -> s.borderBlockStart(Border.solid(px(4), color)))
                    .live(
                        s -> s.ms(pct(mark.offset() * 100)).inlineSize(pct(mark.length() * 100)))));
    var link =
        a(span.detail())
            .id(ElementRef.scoped("row-" + row.key()))
            .grid()
            .gridColumns(COLUMNS)
            .on(CHART.below(px(540)), s -> s.gridColumns(TrackList.of(GridTrack.fr(1), px(64))))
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
    if (related) {
      link.bg(srgb(0x192e42));
    }
    if (selected) {
      link.ariaCurrent(AriaCurrent.TRUE);
    }
    return link;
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
