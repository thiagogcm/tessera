package dev.nthings.tessera.browser.example;

import static dev.nthings.tessera.browser.example.ServiceChart.WIDTH;
import static dev.nthings.tessera.browser.example.ServiceChart.guides;
import static dev.nthings.tessera.browser.example.ServiceFeed.clock;
import static dev.nthings.tessera.browser.example.ServiceStyle.*;
import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssColor.srgb;
import static dev.nthings.tessera.css.CssLength.*;

import dev.nthings.tessera.browser.example.ServiceFeed.Checkout;
import dev.nthings.tessera.browser.example.ServiceFeed.Report;
import dev.nthings.tessera.components.Icon;
import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.core.Role;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.css.Container;
import dev.nthings.tessera.css.CssColor;
import dev.nthings.tessera.css.GridPlacement;
import dev.nthings.tessera.css.GridTrack;
import dev.nthings.tessera.css.Overflow;
import dev.nthings.tessera.css.TextAlign;
import dev.nthings.tessera.css.TrackList;
import dev.nthings.tessera.css.WhiteSpace;
import dev.nthings.tessera.visualization.Bands;
import dev.nthings.tessera.visualization.Bands.Band;
import dev.nthings.tessera.visualization.Distribution.Bucket;
import dev.nthings.tessera.visualization.PlotFrame;
import dev.nthings.tessera.visualization.RegularSeries;
import dev.nthings.tessera.visualization.TimeHeatmap;
import dev.nthings.tessera.visualization.TimeSeries.Sample;
import java.util.List;
import java.util.Optional;
import java.util.function.BiFunction;
import java.util.function.Function;

/// Each row reads across from activity over time to the inspected second and the interval total.
final class ServiceDistribution {
  private record Swatch(long start, String label, CssColor color) {}

  private static final List<Swatch> PALETTE =
      List.of(
          new Swatch(0, "0", srgb(0x1c3848)),
          new Swatch(1, "1–4", srgb(0x20647b)),
          new Swatch(5, "5–19", srgb(0x169b9f)),
          new Swatch(20, "20–49", MINT),
          new Swatch(50, "50–99", GOLD),
          new Swatch(100, "100+", srgb(0xff9065)));

  private static final Container CARD =
      Container.named("latency-panel", Container.Type.INLINE_SIZE);
  static final Bands BANDS = Bands.splitAt(100, 200, 300, 400, 500, 600, 700);

  static List<Bucket> buckets(Report report) {
    return report.latency().histogram(BANDS);
  }

  static Band band(Checkout checkout) {
    return BANDS.bandOf(checkout.millis());
  }

  static String label(Band band) {
    return band.label() + " ms";
  }

  static String key(Band band) {
    return Long.toString(band.first());
  }

  final TimeHeatmap heat;
  private final PlotFrame frame;
  private final TagElement surface;
  private final TagElement heading;
  private final TagElement key;

  ServiceDistribution(RegularSeries<Report> reports, ServiceTimeline timeline) {
    heat = new TimeHeatmap(reports.map(Report::latency), WIDTH, 192, BANDS);
    frame = heat.frame(heat.window().ticks(4, ServiceFeed::clock), heat.ticks());
    surface =
        frame
            .svg("Requests by second and latency", PANEL)
            .child(heat.cells(ServiceDistribution::color).stroke(PANEL).strokeWidth(px(.35)))
            .child(timeline.marks(heat));
    var total = heat.total();
    heading = row().child(strong("Request latency"));
    if (total.size() > 0) {
      var quantiles = row().gap(px(8)).fontSize(px(12));
      for (int p : new int[] {50, 95, 99}) {
        var ms = total.percentile(p).orElseThrow();
        quantiles.child(span("p" + p + " · " + ms + " ms").textColor(p == 95 ? MINT : INK));
      }
      heading.child(quantiles);
    }
    key = row().fontSize(px(12)).textColor(DIM);
    // Match the heatmap's SVG fills when forced colors replace HTML backgrounds.
    var legend = row().child(span("Requests per second"));
    for (var swatch : PALETTE) {
      legend.child(
          div(
                  Icon.svg(12, 12).child(Icon.rect(0, 0, 12, 12, 2).fill(swatch.color())),
                  span(swatch.label()))
              .flex()
              .itemsCenter()
              .gap(px(4)));
    }
    key.child(legend).child(span("Gaps indicate missing reports"));
  }

  private static CssColor color(long count) {
    for (int i = PALETTE.size() - 1; i > 0; i--) {
      var swatch = PALETTE.get(i);
      if (swatch.start() <= count) {
        return swatch.color();
      }
    }
    return PALETTE.getFirst().color();
  }

  static String describe(Sample<List<Bucket>> sample) {
    var summary = new StringBuilder(clock(sample.time()));
    for (var bucket : sample.value()) {
      summary
          .append(", ")
          .append(label(bucket.band()))
          .append(", ")
          .append(bucket.count())
          .append(" requests");
    }
    return summary.toString();
  }

  /// The whole panel. `bind` makes the heatmap interactive, `inspect` the counts of one second and
  /// `bar` those of the range.
  TagElement panel(
      Optional<? extends Sample<?>> active,
      Optional<? extends Sample<?>> position,
      Optional<Sample<Report>> pinned,
      Function<TagElement, IntoElement> bind,
      BiFunction<Bucket, TagElement, IntoElement> inspect,
      BiFunction<Bucket, TagElement, IntoElement> bar) {
    var narrow = CARD.below(rem(32));
    var card =
        box(div(heading))
            .container(CARD)
            .role(Role.GROUP)
            .ariaLabel("Latency distribution")
            .grid()
            .gap(px(14));
    if (heat.series().samples().isEmpty()) {
      return card.child(small("No latency estimate is available.").textColor(DIM));
    }
    var second = position.orElseThrow().time();
    var current = heat.series().at(second);
    var svg = guides(surface.copy(), heat, active, pinned);
    var scale =
        div(span("Latency (ms)"), frame.layout(bind.apply(svg)))
            .grid()
            .gap(px(6))
            .minInlineSize(zero())
            .on(narrow, s -> s.gridColumn(GridPlacement.span(2)));
    var columns =
        div(
                scale,
                current.isPresent()
                    ? column(clock(second), current.orElseThrow().value(), false, inspect)
                    : small(clock(second) + " · no report"),
                column("Range", heat.histogram(), true, bar))
            .grid()
            .gridColumns(
                TrackList.of(GridTrack.flexible(), px(38), fluid(px(52), pct(22), px(184))))
            .on(narrow, s -> s.gridColumns(TrackList.of(GridTrack.fr(3), GridTrack.fr(2))))
            .gap(px(8))
            .fontSize(px(11))
            .textColor(DIM);
    return card.child(columns)
        .child(key)
        .child(
            small(
                    "Counts under the time describe one second. Range totals include all matching requests in the selection.")
                .textColor(DIM));
  }

  // The row labels live on the SVG axis. Repeat them as definition terms for assistive technology.
  private TagElement column(
      String title,
      List<Bucket> buckets,
      boolean range,
      BiFunction<Bucket, TagElement, IntoElement> render) {
    var list =
        dl().m(zero())
            .grid()
            .gridRows(TrackList.equal(buckets.size()))
            .blockSize(px(heat.height()))
            .itemsCenter();
    long peak = range ? buckets.stream().mapToLong(Bucket::count).max().orElse(0) : 0;
    for (var bucket : buckets.reversed()) {
      var value = span().block().relative();
      if (range && bucket.count() > 0) {
        value.child(
            Icon.svg(1, 1)
                .attr("preserveAspectRatio", "none")
                .child(Icon.rect(0, 0, 1, 1, 0).fill(MINT))
                .absolute()
                .insetInlineStart(zero())
                .insetBlockStart(zero())
                .blockSize(pct(100))
                .opacity(.26)
                .rounded(px(2))
                .live(s -> s.inlineSize(pct(100.0 * bucket.count() / peak))));
      }
      value.child(span(Long.toString(bucket.count())).relative().textColor(INK).px(px(4)));
      var name = label(bucket.band());
      var term =
          dt(name).inlineSize(zero()).whiteSpace(WhiteSpace.NOWRAP).overflow(Overflow.HIDDEN);
      if (!range) {
        term.on(CARD.below(rem(32)), s -> s.inlineSize(auto()).me(px(5)));
      }
      list.child(
          div(term, dd().m(zero()).minInlineSize(zero()).child(render.apply(bucket, value)))
              .grid()
              .gridColumns(TrackList.of(GridTrack.maxContent(), GridTrack.flexible()))
              .itemsCenter());
    }
    return div(span(title), list)
        .role(Role.GROUP)
        .ariaLabel(range ? "Range histogram" : "Requests at " + title)
        .grid()
        .gap(px(6))
        .selfStart()
        .textAlign(TextAlign.END);
  }
}
