package dev.nthings.tessera.rebuild.mealie;

import static dev.nthings.tessera.core.Elements.a;
import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.core.Elements.h1;
import static dev.nthings.tessera.core.Elements.h2;
import static dev.nthings.tessera.core.Elements.h3;
import static dev.nthings.tessera.core.Elements.main;
import static dev.nthings.tessera.core.Elements.p;
import static dev.nthings.tessera.core.Elements.section;
import static dev.nthings.tessera.core.Elements.span;

import dev.nthings.tessera.components.Badge;
import dev.nthings.tessera.components.Image;
import dev.nthings.tessera.core.DocumentContent;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.css.Border;
import dev.nthings.tessera.css.Container;
import dev.nthings.tessera.css.CssColor;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.State;
import dev.nthings.tessera.css.TextWrap;
import dev.nthings.tessera.css.Tokens;
import dev.nthings.tessera.document.DocumentElement;
import dev.nthings.tessera.document.components.HeroImage;

/// Marketing homepage matching mealie.io: hero, installation cards, highlights, and feature grids.
final class MealieHome {
  private static final Container PAGE = Container.named("mealie-home", Container.Type.INLINE_SIZE);

  private MealieHome() {}

  static DocumentContent content() {
    return DocumentElement.of(main().id(ElementRef.page("content")).container(PAGE))
        .child(hero())
        .child(installation())
        .child(highlights())
        .child(features())
        .child(imports())
        .child(stack())
        .child(community());
  }

  private static DocumentContent hero() {
    var shot =
        Image.of(
                "/assets/img/home/recipe-page.webp",
                "A Mealie recipe page for Chicken Parmesan, showing the photo, cook times,"
                    + " ingredients and step-by-step instructions")
            .dimensions(1600, 1000)
            .element(
                img ->
                    img.inlineSize(CssLength.pct(100))
                        .rounded(CssLength.px(6))
                        .border(Border.hairline(Tokens.BORDER_SUBTLE)));
    var copy =
        div()
            .children(
                h1()
                    .fontSize(CssLength.px(48))
                    .on(PAGE.below(CssLength.px(380)), s -> s.fontSize(CssLength.px(38)))
                    .fontWeight(700)
                    .lineHeight(1)
                    .mb(CssLength.px(15))
                    .text("Mealie documentation"),
                p()
                    .textColor(MealieTheme.ORANGE)
                    .fontSize(CssLength.px(23))
                    .fontWeight(500)
                    .lineHeight(1.3)
                    .mb(CssLength.px(18))
                    .text("Self-hosted recipe management and meal planning"),
                p()
                    .textColor(Tokens.TEXT_MUTED)
                    .fontSize(CssLength.px(16))
                    .lineHeight(1.75)
                    .maxInlineSize(CssLength.px(510))
                    .mb(CssLength.px(32))
                    .text(
                        "Find instructions for installing, configuring, and using Mealie, along"
                            + " with the API reference and contributor guides."),
                div()
                    .flex()
                    .flexWrap()
                    .gap(CssLength.px(12))
                    .children(
                        heroButton(MealieNav.INTRO, "Read the introduction", true),
                        heroButton("https://demo.mealie.io", "View demo", false)
                            .attr("target", "_blank")
                            .attr("rel", "noopener")));
    return DocumentElement.of(section().py(CssLength.px(60)))
        .child(
            DocumentElement.of(
                    div()
                        .maxInlineSize(MealieTheme.CONTENT)
                        .mx(CssLength.auto())
                        .px(CssLength.px(24))
                        .grid()
                        .gap(CssLength.px(50))
                        .itemsCenter()
                        .on(
                            PAGE.atLeast(CssLength.px(960)),
                            s ->
                                s.gridColumns(
                                    dev.nthings.tessera.css.TrackList.of(
                                        dev.nthings.tessera.css.GridTrack.flexible(),
                                        CssLength.pct(51))))
                        .child(copy))
                .child(HeroImage.of(shot)));
  }

  private static TagElement heroButton(String href, String label, boolean primary) {
    return a(href, label)
        .inlineFlex()
        .itemsCenter()
        .px(CssLength.px(22))
        .py(CssLength.px(8))
        .rounded(CssLength.px(4))
        .fontWeight(700)
        .fontSize(CssLength.px(15))
        .textDecorationNone()
        .border(Border.solid(CssLength.px(2), MealieTheme.ORANGE))
        .bg(primary ? MealieTheme.ORANGE : CssColor.transparent())
        .textColor(primary ? MealieTheme.WHITE : MealieTheme.ORANGE)
        .on(State.HOVER, s -> s.bg(MealieTheme.ORANGE).textColor(MealieTheme.WHITE));
  }

  private static TagElement installation() {
    return section()
        .bg(Tokens.SURFACE_SUBTLE)
        .py(CssLength.px(70))
        .child(
            inner()
                .child(sectionHead(
                    "Installation",
                    "SQLite is the default and works for most installations. Use PostgreSQL for"
                        + " network storage, many concurrent users, or fuzzy search."))
                .child(
                    div()
                        .grid()
                        .gap(CssLength.px(16))
                        .on(
                            PAGE.atLeast(CssLength.px(960)),
                            s ->
                                s.gridColumns(
                                    dev.nthings.tessera.css.TrackList.of(
                                        dev.nthings.tessera.css.GridTrack.flexible(),
                                        dev.nthings.tessera.css.GridTrack.flexible())))
                        .children(
                            deployCard(
                                MealieNav.LIVE
                                    + "/documentation/getting-started/installation/sqlite/",
                                "/assets/icons/sqlite.svg",
                                "SQLite",
                                true,
                                "No separate database server. Recommended for installations with up"
                                    + " to 20 users and local storage."),
                            deployCard(
                                MealieNav.LIVE
                                    + "/documentation/getting-started/installation/postgres/",
                                "/assets/icons/postgres.svg",
                                "PostgreSQL",
                                false,
                                "Use this for network-attached storage, many concurrent users, or"
                                    + " fuzzy search.")))
                .child(
                    div()
                        .flex()
                        .flexWrap()
                        .gap(CssLength.px(24))
                        .mt(CssLength.px(20))
                        .children(
                            MealieUi.orangeLink(
                                MealieNav.LIVE
                                    + "/documentation/getting-started/installation/installation-checklist/",
                                "Installation checklist"),
                            MealieUi.orangeLink(
                                MealieNav.LIVE
                                    + "/documentation/getting-started/installation/backend-config/",
                                "Backend configuration"))));
  }

  private static TagElement deployCard(
      String href, String icon, String title, boolean recommended, String description) {
    var heading =
        span()
            .flex()
            .itemsCenter()
            .gap(CssLength.px(8))
            .fontSize(CssLength.px(18))
            .fontWeight(600)
            .child(span().text(title));
    if (recommended) {
      heading.child(Badge.of("Default").pill());
    }
    return a(href)
        .flex()
        .itemsCenter()
        .gap(CssLength.px(20))
        .p(CssLength.px(28))
        .rounded(CssLength.px(6))
        .bg(Tokens.SURFACE_CARD)
        .border(Border.hairline(Tokens.BORDER_SUBTLE))
        .textDecorationNone()
        .textColor(Tokens.TEXT_PRIMARY)
        .on(State.HOVER, s -> s.borderColor(MealieTheme.ORANGE))
        .children(
            MealieUi.brandIcon(icon, 54),
            div().children(heading, MealieUi.muted(description).fontSize(CssLength.px(14))));
  }

  private static TagElement highlights() {
    return section()
        .py(CssLength.px(70))
        .child(
            inner()
                .children(
                    highlight(
                        false,
                        "Creating recipes",
                        "Import a recipe from a URL, paste structured HTML or JSON, or enter it by"
                            + " hand.",
                        "https://demo.mealie.io/g/home/r/create/url",
                        "Recipe creation demo",
                        "/assets/img/home/recipe-import.webp",
                        "Mealie's recipe import screen, with a recipe URL pasted in ready to"
                            + " scrape"),
                    highlight(
                        true,
                        "Meal planning",
                        "Choose recipes on a calendar, add notes, or let Mealie pick a random"
                            + " recipe.",
                        "https://demo.mealie.io/household/mealplan/planner/view",
                        "Meal planner demo",
                        "/assets/img/home/meal-planner.webp",
                        "Mealie's meal planner, showing a week of breakfasts, lunches and dinners"
                            + " as recipe cards"),
                    highlight(
                        false,
                        "Shopping lists",
                        "Add items by hand or add every ingredient from a recipe. Use labels to"
                            + " keep the list organized.",
                        "https://demo.mealie.io/shopping-lists",
                        "Shopping list demo",
                        "/assets/img/home/shopping-list.webp",
                        "A Mealie shopping list, with items grouped under labels such as Dairy &"
                            + " Eggs and Vegetables & Greens")));
  }

  private static TagElement highlight(
      boolean mediaFirst,
      String title,
      String text,
      String href,
      String link,
      String image,
      String alt) {
    var copy =
        div()
            .children(
                h3().fontSize(CssLength.px(27)).fontWeight(600).mb(CssLength.px(12)).text(title),
                p().textColor(Tokens.TEXT_MUTED)
                    .fontSize(CssLength.px(16))
                    .lineHeight(1.75)
                    .mb(CssLength.px(16))
                    .text(text),
                MealieUi.external(href, link)
                    .textColor(MealieTheme.ORANGE)
                    .fontWeight(600)
                    .textDecorationNone()
                    .on(State.HOVER, s -> s.underline()));
    var media =
        Image.of(image, alt)
            .dimensions(1600, 1000)
            .element(
                img ->
                    img.inlineSize(CssLength.pct(100))
                        .rounded(CssLength.px(6))
                        .border(Border.hairline(Tokens.BORDER_SUBTLE)));
    var row =
        div()
            .grid()
            .gap(CssLength.px(28))
            .itemsCenter()
            .mb(CssLength.px(56))
            .on(
                PAGE.atLeast(CssLength.px(960)),
                s ->
                    s.gridColumns(
                        dev.nthings.tessera.css.TrackList.of(
                            dev.nthings.tessera.css.GridTrack.flexible(),
                            dev.nthings.tessera.css.GridTrack.flexible())));
    if (mediaFirst) {
      row.child(media).child(copy);
    } else {
      row.child(copy).child(media);
    }
    return row;
  }

  private static TagElement features() {
    return section()
        .bg(Tokens.SURFACE_SUBTLE)
        .py(CssLength.px(70))
        .child(
            inner()
                .child(sectionHead("Feature overview"))
                .child(
                    div()
                        .grid()
                        .gap(CssLength.px(16))
                        .on(
                            PAGE.atLeast(CssLength.px(720)),
                            s ->
                                s.gridColumns(
                                    dev.nthings.tessera.css.TrackList.of(
                                        dev.nthings.tessera.css.GridTrack.flexible(),
                                        dev.nthings.tessera.css.GridTrack.flexible())))
                        .on(
                            PAGE.atLeast(CssLength.px(960)),
                            s ->
                                s.gridColumns(
                                    dev.nthings.tessera.css.TrackList.of(
                                        dev.nthings.tessera.css.GridTrack.flexible(),
                                        dev.nthings.tessera.css.GridTrack.flexible(),
                                        dev.nthings.tessera.css.GridTrack.flexible(),
                                        dev.nthings.tessera.css.GridTrack.flexible())))
                        .children(
                            feature(
                                "/assets/icons/search.svg",
                                "Recipe imports",
                                "Import recipes from supported websites with the built-in recipe"
                                    + " scraper."),
                            feature(
                                "/assets/icons/backup.svg",
                                "Backups and restores",
                                "Create and restore full installation backups from the admin"
                                    + " page."),
                            feature(
                                "/assets/icons/editor.svg",
                                "Recipe editor",
                                "Create and edit recipes in the web app. The editor supports"
                                    + " Markdown."),
                            feature(
                                "/assets/icons/calendar.svg",
                                "Meal planning",
                                "Plan breakfast, lunch, dinner, and snacks on a calendar."),
                            feature(
                                "/assets/icons/user.svg",
                                "User accounts",
                                "Invite people with sign-up links or create accounts from the"
                                    + " admin panel."),
                            feature(
                                "/assets/icons/group.svg",
                                "Groups and households",
                                "Share recipes within a group while households keep meal plans and"
                                    + " shopping lists separate."),
                            feature(
                                "/assets/icons/webhook.svg",
                                "Scheduled webhooks",
                                "Send scheduled meal plan data to other services with webhooks."),
                            feature(
                                "/assets/icons/api.svg",
                                "REST API",
                                "Use Mealie through its REST API and interactive OpenAPI"
                                    + " documentation."))));
  }

  private static TagElement feature(String icon, String title, String text) {
    return div()
        .p(CssLength.px(20))
        .rounded(CssLength.px(5))
        .bg(Tokens.SURFACE_CARD)
        .border(Border.hairline(Tokens.BORDER_SUBTLE))
        .children(
            div()
                .flex()
                .itemsCenter()
                .justifyCenter()
                .inlineSize(CssLength.px(35))
                .blockSize(CssLength.px(35))
                .mb(CssLength.px(12))
                .rounded(CssLength.px(4))
                .bg(MealieTheme.ORANGE.mixTransparent(10))
                .child(MealieUi.brandIcon(icon, 19)),
            h3().fontSize(CssLength.px(14)).fontWeight(600).mb(CssLength.px(6)).text(title),
            p().textColor(Tokens.TEXT_MUTED).fontSize(CssLength.px(14)).lineHeight(1.7).text(text));
  }

  private static TagElement imports() {
    var chips =
        div()
            .flex()
            .flexWrap()
            .gap(CssLength.px(8))
            .children(
                chip("Tandoor"),
                chip("Nextcloud Cookbooks"),
                chip("Paprika"),
                chip("Chowdown"),
                chip("Plan to Eat"),
                chip("Recipe Keeper"),
                chip("Copy Me That"),
                chip("My Recipe Box"),
                chip("DVO Cook'n X3"));
    return section()
        .py(CssLength.px(70))
        .child(
            inner()
                .child(
                    sectionHead(
                        "Import from other apps",
                        "Move an existing recipe collection into Mealie from any of these supported"
                            + " apps."))
                .child(chips)
                .child(
                    div()
                        .mt(CssLength.px(20))
                        .child(
                            MealieUi.orangeLink(
                                MealieNav.LIVE + "/documentation/getting-started/features/",
                                "Feature documentation"))));
  }

  private static TagElement stack() {
    return section()
        .py(CssLength.px(32))
        .borderBlockStart(Border.hairline(Tokens.BORDER_SUBTLE))
        .child(
            inner()
                .flex()
                .flexWrap()
                .itemsCenter()
                .gap(CssLength.px(12))
                .children(
                    h2()
                        .m(CssLength.zero())
                        .fontSize(CssLength.px(14))
                        .fontWeight(700)
                        .textColor(Tokens.TEXT_MUTED)
                        .text("TECHNOLOGY STACK"),
                    brandChip("/assets/icons/vue.svg", "Vue.js"),
                    brandChip("/assets/icons/vuetify.svg", "Vuetify"),
                    brandChip("/assets/icons/fastapi.svg", "FastAPI"),
                    brandChip("/assets/icons/docker.svg", "Docker")));
  }

  private static TagElement community() {
    return section()
        .bg(Tokens.SURFACE_SUBTLE)
        .py(CssLength.px(70))
        .child(
            inner()
                .child(sectionHead("Project links"))
                .child(
                    div()
                        .grid()
                        .gap(CssLength.px(16))
                        .on(
                            PAGE.atLeast(CssLength.px(720)),
                            s ->
                                s.gridColumns(
                                    dev.nthings.tessera.css.TrackList.of(
                                        dev.nthings.tessera.css.GridTrack.flexible(),
                                        dev.nthings.tessera.css.GridTrack.flexible())))
                        .on(
                            PAGE.atLeast(CssLength.px(960)),
                            s ->
                                s.gridColumns(
                                    dev.nthings.tessera.css.TrackList.of(
                                        dev.nthings.tessera.css.GridTrack.flexible(),
                                        dev.nthings.tessera.css.GridTrack.flexible(),
                                        dev.nthings.tessera.css.GridTrack.flexible(),
                                        dev.nthings.tessera.css.GridTrack.flexible())))
                        .children(
                            communityCard(
                                "https://discord.gg/QuStdQGSGK",
                                "/assets/icons/discord.svg",
                                "Discord",
                                "Questions, help, and project chat."),
                            communityCard(
                                "https://github.com/mealie-recipes/mealie/issues",
                                "/assets/icons/github.svg",
                                "Issues",
                                "Bug reports and feature requests on GitHub."),
                            communityCard(
                                "https://crowdin.com/project/mealie",
                                "/assets/icons/crowdin.svg",
                                "Translations",
                                "Community translations on Crowdin."),
                            communityCard(
                                "https://github.com/sponsors/hay-kot",
                                "/assets/icons/sponsors.svg",
                                "Funding",
                                "Project funding through GitHub Sponsors."))));
  }

  private static TagElement communityCard(String href, String icon, String title, String text) {
    return a(href)
        .attr("target", "_blank")
        .attr("rel", "noopener")
        .p(CssLength.px(20))
        .rounded(CssLength.px(5))
        .bg(Tokens.SURFACE_CARD)
        .border(Border.hairline(Tokens.BORDER_SUBTLE))
        .textDecorationNone()
        .on(State.HOVER, s -> s.borderColor(MealieTheme.ORANGE))
        .children(
            MealieUi.brandIcon(icon, 22),
            span()
                .block()
                .mt(CssLength.px(10))
                .mb(CssLength.px(4))
                .fontWeight(700)
                .textColor(MealieTheme.ORANGE)
                .text(title),
            MealieUi.muted(text).fontSize(CssLength.px(14)));
  }

  private static TagElement chip(String label) {
    return span()
        .px(CssLength.px(12))
        .py(CssLength.px(6))
        .rounded(CssLength.px(16))
        .border(Border.hairline(Tokens.BORDER_SUBTLE))
        .bg(Tokens.SURFACE_CARD)
        .fontSize(CssLength.px(14))
        .fontWeight(500)
        .text(label);
  }

  private static TagElement brandChip(String icon, String label) {
    return span()
        .inlineFlex()
        .itemsCenter()
        .gap(CssLength.px(7))
        .px(CssLength.px(12))
        .py(CssLength.px(6))
        .rounded(CssLength.px(16))
        .border(Border.hairline(Tokens.BORDER_SUBTLE))
        .bg(Tokens.SURFACE_CARD)
        .fontSize(CssLength.px(14))
        .fontWeight(500)
        .children(MealieUi.brandIcon(icon, 14), span().text(label));
  }

  private static TagElement inner() {
    return div().maxInlineSize(MealieTheme.CONTENT).mx(CssLength.auto()).px(CssLength.px(24));
  }

  private static TagElement sectionHead(String title) {
    return div()
        .mb(CssLength.px(32))
        .child(
            h2()
                .fontSize(CssLength.px(30))
                .fontWeight(600)
                .mb(CssLength.px(8))
                .textWrap(TextWrap.BALANCE)
                .text(title));
  }

  private static TagElement sectionHead(String title, String summary) {
    return sectionHead(title)
        .child(
            p().textColor(Tokens.TEXT_MUTED)
                .fontSize(CssLength.px(16))
                .maxInlineSize(CssLength.px(672))
                .text(summary));
  }
}
