package dev.nthings.tessera.starlight;

import static dev.nthings.tessera.core.Elements.a;
import static dev.nthings.tessera.core.Elements.code;
import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.core.Elements.li;
import static dev.nthings.tessera.core.Elements.p;
import static dev.nthings.tessera.core.Elements.ul;

import dev.nthings.tessera.components.Callout;
import dev.nthings.tessera.components.CodeBlock;
import dev.nthings.tessera.components.ComponentStyle;
import dev.nthings.tessera.components.ContentTabs;
import dev.nthings.tessera.components.CopyButton;
import dev.nthings.tessera.components.Heading;
import dev.nthings.tessera.components.Section;
import dev.nthings.tessera.core.Content;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.css.Animation;
import dev.nthings.tessera.css.Border;
import dev.nthings.tessera.css.CssColor;
import dev.nthings.tessera.css.CssContent;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.Cursor;
import dev.nthings.tessera.css.Keyframes;
import dev.nthings.tessera.css.Media;
import dev.nthings.tessera.css.ScrollTimeline;
import dev.nthings.tessera.css.State;
import dev.nthings.tessera.css.TimelineAxis;
import dev.nthings.tessera.css.Tokens;
import dev.nthings.tessera.css.Transform;
import dev.nthings.tessera.css.TransformOrigin;
import dev.nthings.tessera.css.Transition;

/// Getting Started docs page, matching the live Starlight article.
final class GettingStartedPage {

  private GettingStartedPage() {}

  private static void tip(ComponentStyle<Callout> styles) {
    styles.root(s -> s.rounded(CssLength.zero()).p(CssLength.rem(1))
            .token(Tokens.STATUS_SUCCESS, StarlightTheme.hexLightDark(0xa626e4, 0xdca4ff)))
        .part(Callout.HEADER, s -> s.fontSize(CssLength.rem(1.125))
            .textColor(StarlightTheme.hexLightDark(0x5d167e, 0xeacbff)));
  }

  static Content body() {
    return div()
        .attr("class", "sl-markdown")
        .child(
            p().child(
                    dev.nthings.tessera.core.Elements.text(
                        "Starlight is a full-featured documentation theme built on top of the "))
                .child(a("https://astro.build").text("Astro"))
                .child(
                    dev.nthings.tessera.core.Elements.text(
                        " framework. This guide will help you get started with a new project. See the "))
                .child(a("/manual-setup/").text("manual setup instructions"))
                .child(
                    dev.nthings.tessera.core.Elements.text(
                        " to add Starlight to an existing Astro project.")))
        .child(quickStart())
        .child(updating())
        .child(troubleshooting());
  }

  private static Content quickStart() {
    return Section.of("quick-start", "Quick Start")
        .children(
            heading3("create-a-new-project", "Create a new project"),
            p(
                "Create a new Astro + Starlight project by running the following command in your terminal:"),
            pkgTabs(
                "create-tabs",
                "npm create astro@latest -- --template starlight",
                "pnpm create astro --template starlight",
                "yarn create astro --template starlight"),
            p().child(dev.nthings.tessera.core.Elements.text("This will create a new "))
                .child(a("/guides/project-structure/").text("project directory"))
                .child(
                    dev.nthings.tessera.core.Elements.text(
                        " with all the necessary files and configurations for your site.")),
            Callout.of(
                    Callout.Kind.TIP,
                    p().child(
                            dev.nthings.tessera.core.Elements.text(
                                "Try Starlight in your browser: "))
                        .child(
                            a("https://stackblitz.com/github/withastro/starlight/tree/main/examples/basics")
                                .text("open the template on StackBlitz"))
                        .child(dev.nthings.tessera.core.Elements.text(".")))
                .title("See it in action")
                .scopeStyles(GettingStartedPage::tip),
            heading3("start-the-development-server", "Start the development server"),
            p().child(dev.nthings.tessera.core.Elements.text("When working locally, "))
                .child(
                    a("https://docs.astro.build/en/reference/cli-reference/#astro-dev")
                        .text("Astro’s development server"))
                .child(
                    dev.nthings.tessera.core.Elements.text(
                        " lets you preview your work and automatically refreshes your browser when you make changes.")),
            p(
                "Inside your project directory, run the following command to start the development server:"),
            pkgTabs("dev-tabs", "npm run dev", "pnpm dev", "yarn dev"),
            p(
                "This will log a message to your terminal with the URL of your local preview. Open this URL to start browsing your site."),
            heading3("add-content", "Add content"),
            p("Starlight is ready for you to add new content, or bring your existing files!"),
            p().child(
                    dev.nthings.tessera.core.Elements.text(
                        "Add new pages to your site by creating Markdown files in the "))
                .child(code("src/content/docs/"))
                .child(dev.nthings.tessera.core.Elements.text(" directory.")),
            p().child(
                    dev.nthings.tessera.core.Elements.text(
                        "Read more about file-based routing and support for MDX and Markdoc files in the "))
                .child(a("/guides/pages/").text("“Pages”"))
                .child(dev.nthings.tessera.core.Elements.text(" guide.")),
            heading3("next-steps", "Next steps"),
            ul(
                li().child(dev.nthings.tessera.core.Elements.strong("Configure:"))
                    .child(
                        dev.nthings.tessera.core.Elements.text(" Learn about common options in "))
                    .child(a("/guides/customization/").text("“Customizing Starlight”"))
                    .child(dev.nthings.tessera.core.Elements.text(".")),
                li().child(dev.nthings.tessera.core.Elements.strong("Navigate:"))
                    .child(dev.nthings.tessera.core.Elements.text(" Set up your sidebar with the "))
                    .child(a("/guides/sidebar/").text("“Sidebar Navigation”"))
                    .child(dev.nthings.tessera.core.Elements.text(" guide.")),
                li().child(dev.nthings.tessera.core.Elements.strong("Components:"))
                    .child(
                        dev.nthings.tessera.core.Elements.text(
                            " Discover built-in cards, tabs, and more in the "))
                    .child(a("/components/using-components/").text("“Components”"))
                    .child(dev.nthings.tessera.core.Elements.text(" guide.")),
                li().child(dev.nthings.tessera.core.Elements.strong("Extend:"))
                    .child(
                        dev.nthings.tessera.core.Elements.text(
                            " Explore community add-ons in our "))
                    .child(a("/resources/plugins/").text("“Plugins”"))
                    .child(dev.nthings.tessera.core.Elements.text(" and "))
                    .child(a("/resources/themes/").text("“Themes”"))
                    .child(dev.nthings.tessera.core.Elements.text(" catalogs.")),
                li().child(dev.nthings.tessera.core.Elements.strong("Deploy:"))
                    .child(dev.nthings.tessera.core.Elements.text(" Publish your work with the "))
                    .child(
                        a("https://docs.astro.build/en/guides/deploy/").text("“Deploy your site”"))
                    .child(dev.nthings.tessera.core.Elements.text(" guide in the Astro docs."))));
  }

  private static Content updating() {
    return Section.of("updating-starlight", "Updating Starlight")
        .children(
            Callout.of(
                    Callout.Kind.TIP,
                    "Because Starlight is beta software, there will be frequent updates and improvements. Be sure to update Starlight regularly!")
                .title("Tip")
                .scopeStyles(GettingStartedPage::tip),
            p(
                "Starlight is an Astro integration. You can update it and other Astro packages by running the following command in your terminal:"),
            pkgTabs(
                "upgrade-tabs",
                "npx @astrojs/upgrade",
                "pnpm dlx @astrojs/upgrade",
                "yarn dlx @astrojs/upgrade"),
            p().child(dev.nthings.tessera.core.Elements.text("See the "))
                .child(
                    a("https://github.com/withastro/starlight/blob/main/packages/starlight/CHANGELOG.md")
                        .text("Starlight changelog"))
                .child(
                    dev.nthings.tessera.core.Elements.text(
                        " for a full list of the changes made in each release.")));
  }

  private static Content troubleshooting() {
    return Section.of("troubleshooting-starlight", "Troubleshooting Starlight")
        .children(
            p().child(dev.nthings.tessera.core.Elements.text("Use the "))
                .child(a("/reference/configuration/").text("project configuration"))
                .child(dev.nthings.tessera.core.Elements.text(" and "))
                .child(
                    a("/reference/frontmatter/").text("individual page frontmatter configuration"))
                .child(
                    dev.nthings.tessera.core.Elements.text(
                        " reference pages to ensure that your Starlight site is configured and functioning properly. See the guides in the sidebar for help adding content and customizing your Starlight site.")),
            p().child(
                    dev.nthings.tessera.core.Elements.text(
                        "If your answer cannot be found in these docs, please visit the "))
                .child(a("https://docs.astro.build").text("full Astro Docs"))
                .child(
                    dev.nthings.tessera.core.Elements.text(
                        " for complete Astro documentation. Your question may be answered by understanding how Astro works in general, underneath this Starlight theme.")),
            p().child(dev.nthings.tessera.core.Elements.text("You can also check for any known "))
                .child(
                    a("https://github.com/withastro/starlight/issues")
                        .text("Starlight issues on GitHub"))
                .child(dev.nthings.tessera.core.Elements.text(", and get help in the "))
                .child(a("https://astro.build/chat/").text("Astro Discord"))
                .child(
                    dev.nthings.tessera.core.Elements.text(
                        " from our active, friendly community! Post questions in our "))
                .child(code("#support"))
                .child(
                    dev.nthings.tessera.core.Elements.text(
                        " forum with the “starlight” tag, or visit our dedicated "))
                .child(code("#starlight"))
                .child(
                    dev.nthings.tessera.core.Elements.text(
                        " channel to discuss current development and more!")));
  }

  private static Heading heading3(String id, String title) {
    var ref = ElementRef.page(id);
    return Heading.of(3, title).id(ref).outline(ref).permalink().styles(StarlightStyles.SUBHEADING);
  }

  private static ContentTabs pkgTabs(String id, String npm, String pnpm, String yarn) {
    return ContentTabs.of("Package manager")
        .scopeId(id)
        .unstyled()
        .scopeStyles(scope -> scope
            .part(ContentTabs.TAB_LIST, s -> s.flex().flexWrap()
                .borderBlockEnd(Border.solid(CssLength.px(2), Tokens.BORDER_SUBTLE)))
            .part(ContentTabs.TAB, s -> s
                .border(Border.none())
                .mb(CssLength.px(-2)).borderBlockEnd(Border.solid(CssLength.px(2), CssColor.transparent()))
                .bg(CssColor.transparent()).textColor(Tokens.TEXT_MUTED)
                .fontSize(CssLength.rem(1)).fontWeight(500)
                .px(CssLength.rem(1.25)).py(CssLength.rem(0.25)).cursor(Cursor.POINTER)
                .transition(Transition.controlFeedback())
                .on(State.anyOf(State.HOVER, State.FOCUS_VISIBLE), h -> h.textColor(Tokens.TEXT_PRIMARY))
                .on(State.FOCUS_VISIBLE, focus -> focus.focusRing(Tokens.ACCENT_PRIMARY))
                .on(State.SELECTED, selected -> selected.textColor(Tokens.TEXT_PRIMARY)
                    .fontWeight(700).borderBlockEnd(Border.solid(CssLength.px(2), Tokens.ACCENT_PRIMARY))))
            .part(ContentTabs.PANEL, s -> s.pt(CssLength.rem(1))))
        .tab("npm", "npm", terminal(npm))
        .tab("pnpm", "pnpm", terminal(pnpm))
        .tab("yarn", "Yarn", terminal(yarn));
  }

  private static TagElement terminal(String command) {
    // Each package manager has an independent scroller, even inside the same tab set.
    var line = ScrollTimeline.named("terminal");
    var progress = Keyframes.named("terminal-position")
        .start(s -> s.transform(Transform.scaleX(0)))
        .end(s -> s.transform(Transform.scaleX(1)));
    var block = CodeBlock.of(command).language("shell").filename("Terminal window").plain()
        .scopeStyles(scope -> scope
            .root(s -> s.timelineScope(line).my(CssLength.zero()).rounded(CssLength.zero()).bg(Tokens.SURFACE_SUBTLE))
            .part(CodeBlock.HEADER, s -> s.relative().py(CssLength.rem(0.25)).gap(CssLength.rem(0.75))
                .after(bar -> bar.content(CssContent.empty()).absolute().insetBlockEnd(CssLength.zero())
                    .insetInlineStart(CssLength.zero()).inlineSize(CssLength.pct(100))
                    .blockSize(CssLength.px(2)).bg(Tokens.ACCENT_PRIMARY)
                    .transformOrigin(TransformOrigin.LEFT).transform(Transform.scaleX(0))
                    .on(Media.MOTION_SAFE, safe -> safe
                        .animation(Animation.scrollProgress(progress, line).fill(Animation.Fill.FORWARDS)))))
            .select(":scope .code-header::before", s -> s.content(CssContent.decorative("● ● ●"))
                .textColor(Tokens.BORDER_SUBTLE))
            .part(CodeBlock.PRE, s -> s.textColor(Tokens.ACCENT_TEXT).py(CssLength.rem(0.875)).scrollTimeline(line, TimelineAxis.INLINE))
            .part(CodeBlock.LINE, s -> s.px(CssLength.rem(1))));
    var copy = CopyButton.of(block.source()).unstyled()
        .styles(s -> s.bg(Tokens.SURFACE_CARD)
            .border(Border.hairline(Tokens.BORDER_SUBTLE)).rounded(Tokens.RADIUS_SM)
            .transition(Transition.controlFeedback())
            .on(State.anyOf(State.HOVER, State.FOCUS_VISIBLE), h -> h.borderColor(Tokens.ACCENT_PRIMARY))
            .on(State.FOCUS_VISIBLE, focus -> focus.focusRing(Tokens.ACCENT_PRIMARY))
            .px(CssLength.rem(0.5)).fontSize(Tokens.FONT_SIZE_XS).cursor(Cursor.POINTER));
    var tools = div(copy).absolute().insetBlockStart(CssLength.rem(0.25))
        .insetInlineEnd(CssLength.rem(0.5)).fontSize(Tokens.FONT_SIZE_XS);
    return div(block, tools).relative();
  }
}
