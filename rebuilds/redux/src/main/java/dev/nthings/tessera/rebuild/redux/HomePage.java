package dev.nthings.tessera.rebuild.redux;

import module java.base;
import module dev.nthings.tessera.compiler;

import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.*;
import static dev.nthings.tessera.markdown.Markdown.md;

final class HomePage {
  private static final CssLength MEASURE = px(1286);
  // Leave room for four columns and three gaps after the 15px page gutters.
  private static final Layout.Switcher FEATURES =
      Layout.switcher(px(967), rem(2));

  private HomePage() {}

  static Content body() {
    return Chrome.content(main()).flex().flexCol()
        .children(hero(), features(), libraries());
  }

  private static TagElement hero() {
    return header()
        .bg(CssColor.lightDark("#764abc", "#593d88"))
        .textColor(CssColor.white())
        .textAlign(TextAlign.CENTER)
        .py(rem(4))
        .on(Chrome.WIDTHS.only(Chrome.Width.PHONE), s -> s.py(px(30)))
        .px(rem(1))
        .children(
            h1("Redux").styles(Layout.center(MEASURE)).typography(ReduxTheme.TITLE.weight(700))
                .on(Chrome.WIDTHS.only(Chrome.Width.PHONE), s -> s.fontSize(px(45))
                    .maxInlineSize(px(300))).my(zero()),
            p("A JS library for predictable and maintainable global state management")
                .styles(Layout.center(MEASURE))
                .fontSize(rem(1.5))
                .on(Chrome.WIDTHS.only(Chrome.Width.PHONE), s -> s.fontSize(px(22.5))
                    .maxInlineSize(px(300)))
                .mt(rem(1)),
            div()
                .mt(rem(1.25))
                .on(Chrome.WIDTHS.only(Chrome.Width.PHONE), s -> s.mt(px(18.75)))
                .flex()
                .justifyCenter()
                .child(Chrome.pillLink(Catalog.href(Catalog.GETTING_STARTED), "Get Started")));
  }

  private static TagElement features() {
    return section()
        .pt(rem(2)).pb(rem(3.25))
        .px(px(15))
        .on(Chrome.WIDTHS.only(Chrome.Width.PHONE), s -> s.pt(px(25)).pb(rem(2.875)))
        .child(
            div()
                .styles(Layout.center(MEASURE))
                .styles(FEATURES)
                .on(Chrome.WIDTHS.only(Chrome.Width.PHONE), s -> s.rowGap(px(15)))
                .children(
                    feature(
                        FeatureIcons.predictable(),
                        "Predictable",
                        md("Redux helps you write applications that **behave consistently**, run in different environments (client, server, and native), and are **easy to test**.")),
                    feature(
                        FeatureIcons.centralized(),
                        "Centralized",
                        md("Centralizing your application's state and logic enables powerful capabilities like **undo/redo**, **state persistence**, and much more.")),
                    feature(
                        FeatureIcons.debuggable(),
                        "Debuggable",
                        md("The Redux DevTools make it easy to trace **when, where, why, and how your application's state changed**. Redux's architecture lets you log changes, use **\"time-travel debugging\"**, and even send complete error reports to a server.")),
                    feature(
                        FeatureIcons.flexible(),
                        "Flexible",
                        md("Redux **works with any UI layer**, and has **a large ecosystem of addons** to fit your needs."))));
  }

  private static TagElement feature(TagElement icon, String title, Content content) {
    return div()
        .styles(FEATURES.item())
        .on(Chrome.WIDTHS.only(Chrome.Width.PHONE), s -> s.fontSize(px(15)))
        .children(
            div().flex().justifyCenter().child(icon),
            h2(title).typography(ReduxTheme.SUBSECTION).textAlign(TextAlign.CENTER)
                .mt(rem(1.5)).mb(rem(1))
                .on(Chrome.WIDTHS.only(Chrome.Width.PHONE), s -> s.fontSize(px(22.5)).mb(px(15))),
            content);
  }

  private static TagElement libraries() {
    var page = Layout.frame(MEASURE, MEASURE, px(15));
    return section()
        .styles(page)
        .py(rem(2))
        .on(Chrome.WIDTHS.only(Chrome.Width.PHONE), s -> s.py(px(30)).fontSize(px(15)))
        .children(
            h2("Other Libraries from the Redux Team")
                .styles(page.content()).textAlign(TextAlign.CENTER)
                .fontSize(em(1.5)).lineHeight(1.25).mb(em(0.667)),
            div().styles(page.content()).grid()
                .gridColumns(TrackList.equal(3)).gap(rem(2))
                .on(Chrome.WIDTHS.only(Chrome.Width.PHONE), s -> s.gridColumns(TrackList.equal(1)).gap(px(18.75)))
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
            h2().textAlign(TextAlign.CENTER).fontSize(em(1.5)).lineHeight(1.25).mb(em(0.667))
                .child(a(href, title).textColor(Tokens.ACCENT_TEXT).textDecorationNone()),
            p(text).textAlign(TextAlign.CENTER));
  }
}
