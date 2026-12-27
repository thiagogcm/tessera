package dev.nthings.tessera.rebuild.redux;

import static dev.nthings.tessera.core.Elements.a;
import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.core.Elements.h1;
import static dev.nthings.tessera.core.Elements.h2;
import static dev.nthings.tessera.core.Elements.header;
import static dev.nthings.tessera.core.Elements.main;
import static dev.nthings.tessera.core.Elements.p;
import static dev.nthings.tessera.core.Elements.section;
import static dev.nthings.tessera.core.Elements.strong;
import static dev.nthings.tessera.core.Elements.text;

import dev.nthings.tessera.core.DocumentContent;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.css.CssColor;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.Layout;
import dev.nthings.tessera.css.TextAlign;
import dev.nthings.tessera.css.Tokens;
import dev.nthings.tessera.css.TrackList;
import dev.nthings.tessera.document.DocumentElement;

final class HomePage {
  private static final CssLength MEASURE = CssLength.px(1286);
  // Leave room for four columns and three gaps after the 15px page gutters.
  private static final Layout.Switcher FEATURES =
      Layout.switcher(CssLength.px(967), CssLength.rem(2));

  private HomePage() {}

  static DocumentContent body() {
    return DocumentElement.of(div().flex().flexCol())
        .child(hero())
        .child(
            main()
                .children(
                    features(),
                    libraries()));
  }

  private static TagElement hero() {
    return header()
        .bg(CssColor.lightDark(ReduxTheme.hex("#764abc"), ReduxTheme.hex("#593d88")))
        .textColor(CssColor.white())
        .textAlign(TextAlign.CENTER)
        .py(CssLength.rem(4))
        .on(Chrome.WIDTHS.only(Chrome.Width.PHONE), s -> s.py(CssLength.px(30)))
        .px(CssLength.rem(1))
        .children(
            h1("Redux").styles(Layout.center(MEASURE)).typography(ReduxTheme.TITLE.weight(700))
                .on(Chrome.WIDTHS.only(Chrome.Width.PHONE), s -> s.fontSize(CssLength.px(45))
                    .maxInlineSize(CssLength.px(300))).my(CssLength.zero()),
            p("A JS library for predictable and maintainable global state management")
                .styles(Layout.center(MEASURE))
                .fontSize(CssLength.rem(1.5))
                .on(Chrome.WIDTHS.only(Chrome.Width.PHONE), s -> s.fontSize(CssLength.px(22.5))
                    .maxInlineSize(CssLength.px(300)))
                .mt(CssLength.rem(1)),
            div()
                .mt(CssLength.rem(1.25))
                .on(Chrome.WIDTHS.only(Chrome.Width.PHONE), s -> s.mt(CssLength.px(18.75)))
                .flex()
                .justifyCenter()
                .child(Chrome.pillLink(Catalog.href(Catalog.GETTING_STARTED), "Get Started")));
  }

  private static TagElement features() {
    return section()
        .pt(CssLength.rem(2)).pb(CssLength.rem(3.25))
        .px(CssLength.px(15))
        .on(Chrome.WIDTHS.only(Chrome.Width.PHONE), s -> s.pt(CssLength.px(25)).pb(CssLength.rem(2.875)))
        .child(
            div()
                .styles(Layout.center(MEASURE))
                .styles(FEATURES)
                .on(Chrome.WIDTHS.only(Chrome.Width.PHONE), s -> s.rowGap(CssLength.px(15)))
                .children(
                    feature(
                        FeatureIcons.predictable(),
                        "Predictable",
                        p(
                            text("Redux helps you write applications that "),
                            strong("behave consistently"),
                            text(
                                ", run in different environments (client, server, and native), and are "),
                            strong("easy to test"),
                            text("."))),
                    feature(
                        FeatureIcons.centralized(),
                        "Centralized",
                        p(
                            text(
                                "Centralizing your application's state and logic enables powerful capabilities like "),
                            strong("undo/redo"),
                            text(", "),
                            strong("state persistence"),
                            text(", and much more."))),
                    feature(
                        FeatureIcons.debuggable(),
                        "Debuggable",
                        p(
                            text("The Redux DevTools make it easy to trace "),
                            strong("when, where, why, and how your application's state changed"),
                            text(". Redux's architecture lets you log changes, use "),
                            strong("\"time-travel debugging\""),
                            text(", and even send complete error reports to a server."))),
                    feature(
                        FeatureIcons.flexible(),
                        "Flexible",
                        p(
                            text("Redux "),
                            strong("works with any UI layer"),
                            text(", and has "),
                            strong("a large ecosystem of addons"),
                            text(" to fit your needs.")))));
  }

  private static TagElement feature(TagElement icon, String title, TagElement content) {
    return div()
        .styles(FEATURES.item())
        .on(Chrome.WIDTHS.only(Chrome.Width.PHONE), s -> s.fontSize(CssLength.px(15)))
        .children(
            div().flex().justifyCenter().child(icon),
            h2(title).typography(ReduxTheme.SUBSECTION).textAlign(TextAlign.CENTER)
                .mt(CssLength.rem(1.5)).mb(CssLength.rem(1))
                .on(Chrome.WIDTHS.only(Chrome.Width.PHONE), s -> s.fontSize(CssLength.px(22.5)).mb(CssLength.px(15))),
            content);
  }

  private static TagElement libraries() {
    var page = Layout.frame(MEASURE, MEASURE, CssLength.px(15));
    return section()
        .styles(page)
        .py(CssLength.rem(2))
        .on(Chrome.WIDTHS.only(Chrome.Width.PHONE), s -> s.py(CssLength.px(30)).fontSize(CssLength.px(15)))
        .children(
            h2("Other Libraries from the Redux Team")
                .styles(page.content()).textAlign(TextAlign.CENTER)
                .fontSize(CssLength.em(1.5)).lineHeight(1.25).mb(CssLength.em(0.667)),
            div().styles(page.content()).grid()
                .gridColumns(TrackList.equal(3)).gap(CssLength.rem(2))
                .on(Chrome.WIDTHS.only(Chrome.Width.PHONE), s -> s.gridColumns(TrackList.equal(1)).gap(CssLength.px(18.75)))
                .children(
                    library(
                        Catalog.href("/toolkit"),
                        "Redux Toolkit",
                        "The official, opinionated, batteries-included toolset for efficient Redux development"),
                    library(
                        Catalog.href("/react-redux"),
                        "React Redux",
                        "Official React bindings for Redux"),
                    library(
                        Catalog.href("/reselect"),
                        "Reselect",
                        "A memoized selector library for Redux")));
  }

  private static TagElement library(String href, String title, String text) {
    return div()
        .children(
            h2().textAlign(TextAlign.CENTER).fontSize(CssLength.em(1.5)).lineHeight(1.25).mb(CssLength.em(0.667))
                .child(a(href, title).textColor(Tokens.ACCENT_TEXT).textDecorationNone()),
            p(text).textAlign(TextAlign.CENTER));
  }
}
