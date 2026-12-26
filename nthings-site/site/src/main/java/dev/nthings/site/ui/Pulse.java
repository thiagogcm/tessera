package dev.nthings.site.ui;

import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.pct;
import static dev.nthings.tessera.css.CssLength.px;
import static dev.nthings.tessera.css.CssLength.rem;
import static dev.nthings.tessera.css.CssLength.zero;

import dev.nthings.site.content.Project;
import dev.nthings.site.design.Look;
import dev.nthings.tessera.core.InputType;
import dev.nthings.tessera.core.Role;
import dev.nthings.tessera.core.Scope;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.core.ViewContext;
import dev.nthings.tessera.css.*;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/// The commits of each project, week by week, as the channels of a logic analyzer.
public record Pulse(List<Channel> channels, LocalDate today) implements Scope {
  private static final int WEEKS = 30;
  private static final int COLUMN = 10;
  private static final int HEIGHT = 24;

  /// The trace appears from its oldest week to this one.
  private static final Keyframes SWEEP =
      Keyframes.named("pulse-sweep")
          .start(s -> s.clipPath(upTo(zero())))
          .end(s -> s.clipPath(upTo(pct(100))));

  private static CssShape upTo(CssLength x) {
    return CssShape.polygon(
        new CssShape.Point(zero(), pct(0)),
        new CssShape.Point(x, pct(0)),
        new CssShape.Point(x, pct(100)),
        new CssShape.Point(zero(), pct(100)));
  }

  /// One project and its commits in each week, oldest first.
  public record Channel(String name, List<Integer> weeks) {
    int total() {
      return weeks.stream().mapToInt(Integer::intValue).sum();
    }
  }

  /// The weeks that end on `today`.
  public static Pulse of(List<Project> projects, LocalDate today) {
    return new Pulse(
        projects.stream()
            .filter(project -> !project.commits().isEmpty())
            .map(project -> new Channel(project.title(), weeks(project.commits(), today)))
            .toList(),
        today);
  }

  private static List<Integer> weeks(List<LocalDate> commits, LocalDate today) {
    var counts = new int[WEEKS];
    for (var day : commits) {
      var week = WEEKS - 1 - (int) Math.floorDiv(ChronoUnit.DAYS.between(day, today), 7);
      if (week >= 0 && week < WEEKS) {
        counts[week]++;
      }
    }
    return IntStream.of(counts).boxed().toList();
  }

  @Override
  public String scopeName() {
    return "pulse";
  }

  @Override
  public void configureScope(ScopeStyle scope) {
    scope
        .root(s -> s.typography(Look.LABEL).textColor(Tokens.TEXT_MUTED))
        .select(":scope > div", s -> s.grid().rowGap(rem(0.375)))
        .select(
            ":scope > div > div",
            s ->
                s.grid()
                    .gridColumns(TrackList.of(rem(3.75), GridTrack.flexible(), rem(1.75)))
                    .colGap(rem(0.75))
                    .itemsEnd())
        .select(
            ":scope svg",
            s ->
                s.block()
                    .inlineSize(pct(100))
                    .blockSize(px(HEIGHT + 2))
                    .on(
                        Media.MOTION_SAFE,
                        m ->
                            m.animation(
                                Animation.of(SWEEP, CssDuration.ms(1400), Easing.easeOut()))))
        .select(":scope .wire", s -> s.stroke(Look.TRACE).strokeWidth(px(2)))
        .select(":scope .now", s -> s.stroke(Look.SIGNAL_LINE).strokeWidth(px(2)))
        .select(
            ":scope .latest",
            s -> s.textAlign(TextAlign.END).tabularNums().textColor(Tokens.TEXT_PRIMARY))
        .select(
            ":scope figcaption",
            s -> s.mb(rem(0.5)).flex().flexWrap().justifyBetween().gap(rem(0.25)))
        .select(":scope figcaption strong", s -> s.textColor(Tokens.TEXT_PRIMARY))
        .select(
            ":scope input",
            s ->
                s.ms(rem(4.25))
                    .inlineSize(pct(100).minus(rem(6.5)))
                    .blockSize(rem(1.75))
                    .accentColor(Tokens.ACCENT_PRIMARY)
                    .cursor(Cursor.POINTER))
        .select(":scope .cursor", s -> s.fill(Look.SIGNAL_LINE).opacity(0.28));
  }

  /// A level for each week, joined by upright edges. Quiet and busy weeks share the scale, so a
  /// week's level grows with the root of its commits.
  private static TagElement trace(Channel channel, int busiest) {
    var data = new StringBuilder();
    var last = "";
    for (var week = 0; week < WEEKS; week++) {
      var level = Math.sqrt(channel.weeks().get(week) / (double) busiest) * HEIGHT;
      var y = Svg.number(HEIGHT + 1 - level);
      if (week == WEEKS - 1) {
        last = "M" + week * COLUMN + " " + y + "H" + WEEKS * COLUMN;
        data.append("V").append(y);
      } else {
        data.append(week == 0 ? "M0 " + y : "V" + y).append("H").append((week + 1) * COLUMN);
      }
    }
    return Svg.drawing(WEEKS * COLUMN, HEIGHT + 2)
        .ariaHidden(true)
        .attr("preserveAspectRatio", "none")
        .children(
            Svg.rect((WEEKS - 1) * COLUMN, 0, COLUMN, HEIGHT + 2).attr("class", "cursor"),
            Svg.path(data.toString())
                .attr("class", "wire")
                .attr("vector-effect", "non-scaling-stroke"),
            Svg.path(last).attr("class", "now").attr("vector-effect", "non-scaling-stroke"));
  }

  @Override
  public TagElement expand(ViewContext context) {
    var busiest =
        channels.stream()
            .flatMap(c -> c.weeks().stream())
            .mapToInt(Integer::intValue)
            .max()
            .orElse(1);
    var summary =
        channels.stream()
            .map(channel -> channel.name() + " " + channel.total())
            .collect(Collectors.joining(", ", "Commits in the last " + WEEKS + " weeks: ", "."));
    var dates =
        IntStream.range(0, WEEKS)
            .mapToObj(i -> Look.DAY.format(today.minusWeeks(WEEKS - 1L - i)))
            .toList();
    return figure(
            figcaption(strong("Commits per week"), span("Through " + dates.getLast())),
            div()
                .role(Role.IMG)
                .ariaLabel(summary)
                .children(
                    channels.stream()
                        .map(channel ->
                            div(
                                    span(channel.name()),
                                    trace(channel, Math.max(busiest, 1)),
                                    span("" + channel.weeks().getLast()).attr("class", "latest"))
                                .attr(
                                    "data-counts",
                                    channel.weeks().stream()
                                        .map(String::valueOf)
                                        .collect(Collectors.joining(","))))),
            input(InputType.RANGE)
                .ariaLabel("Week ending")
                .attr("min", "0")
                .attr("max", Integer.toString(WEEKS - 1))
                .attr("value", Integer.toString(WEEKS - 1))
                .attr("data-weeks", String.join(",", dates))
                .boolAttr("hidden"))
        .attr("data-activity", "")
        .attr("data-step", Integer.toString(COLUMN));
  }
}
