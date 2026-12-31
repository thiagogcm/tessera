package dev.nthings.tessera.browser.example;

import static dev.nthings.tessera.css.CssLength.px;

import dev.nthings.tessera.browser.BrowserRoot;
import dev.nthings.tessera.browser.Live;
import dev.nthings.tessera.browser.LiveContent;
import dev.nthings.tessera.browser.LiveContext;
import dev.nthings.tessera.browser.LiveElement;
import dev.nthings.tessera.browser.visualization.LinkedMarks;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.core.Role;
import dev.nthings.tessera.visualization.LinkedSelection;
import dev.nthings.tessera.visualization.TimeNavigation;

final class WaterfallDemo {
  private final Checkout checkout;
  private final DetailLinks<Checkout.Span> links;
  private final LinkedSelection<String> selection;
  private final TimeNavigation navigation = TimeNavigation.full(Checkout.FULL);
  private final RangeBrush brush = new RangeBrush(navigation);
  private boolean longest;

  private WaterfallDemo(String host) {
    checkout = new Checkout(host);
    links = new DetailLinks<>(checkout.trace, Checkout.Span::detail, "request");
    selection = links.selection;
  }

  static IntoElement fallback(String host) {
    var data = new Checkout(host);
    var panel =
        data.panel()
            .child(data.services(""))
            .child(data.rows(Checkout.FULL, "", "", false, (_, link) -> link));
    for (var row : data.trace.rows()) {
      panel.child(data.detail(row).id(row.value().detail()));
    }
    return panel;
  }

  static BrowserRoot mount(String host) {
    return BrowserRoot.mount(host, new WaterfallDemo(host)::view);
  }

  private LiveContent view(LiveContext context) {
    var root = context.root();
    var marks = new LinkedMarks<>(root, selection);
    var window = navigation.viewport().window();
    var selected = selection.selected();
    var pinned = checkout.trace.find(selected).orElseThrow();
    var card = checkout.detail(pinned).role(Role.STATUS);
    if (window.clip(pinned).isEmpty()) {
      card.child(
          Elements.strong("Outside the visible window")
              .block()
              .mt(px(8))
              .textColor(Checkout.Service.STOCK.color));
    }
    var inspector = Elements.aside(links.anchors(), card).ariaLabel(checkout.label("Span details"));
    return LiveElement.of(checkout.panel())
        .child(checkout.services(selected))
        .child(brush.view(root))
        .child(
            LiveElement.of(Elements.div().flex().flexWrap().gap(px(8)))
                .child(
                    Ui.button(
                        "Zoom to span",
                        root.update(() ->
                            navigation.navigate(
                                navigation.viewport().brush(pinned.start(), pinned.end())))))
                .child(
                    Ui.button(
                        "Reset range",
                        root.update(() -> navigation.navigate(navigation.viewport().reset()))))
                .child(
                    Ui.button(
                        longest ? "Order by start" : "Longest first",
                        root.update(() -> longest = !longest))))
        .child(
            Live.compose(at ->
                checkout.rows(
                    window,
                    selected,
                    selection.highlighted(),
                    longest,
                    (key, link) -> at.place(marks.bind(link, key)))))
        .child(inspector)
        .child(Live.effect("selection", services -> links.follow(root, services)));
  }
}
