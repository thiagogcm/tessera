package dev.nthings.tessera.showcase;

import static dev.nthings.tessera.core.Elements.a;
import static dev.nthings.tessera.core.Elements.button;
import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.core.Elements.p;
import static dev.nthings.tessera.core.Elements.span;
import static dev.nthings.tessera.core.Elements.text;

import dev.nthings.tessera.components.Grid;
import dev.nthings.tessera.core.Role;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.css.Animatable;
import dev.nthings.tessera.css.Animation;
import dev.nthings.tessera.css.Border;
import dev.nthings.tessera.css.Container;
import dev.nthings.tessera.css.CssDuration;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.Easing;
import dev.nthings.tessera.css.Group;
import dev.nthings.tessera.css.Keyframes;
import dev.nthings.tessera.css.Overflow;
import dev.nthings.tessera.css.Resize;
import dev.nthings.tessera.css.ScrollTimeline;
import dev.nthings.tessera.css.Spring;
import dev.nthings.tessera.css.State;
import dev.nthings.tessera.css.StyleBlock;
import dev.nthings.tessera.css.TextWrap;
import dev.nthings.tessera.css.TimelineAxis;
import dev.nthings.tessera.css.Tokens;
import dev.nthings.tessera.css.Transform;
import dev.nthings.tessera.css.Transition;
import dev.nthings.tessera.css.Translation;
import java.util.List;
import java.util.Map;

/// Scroll-driven animation, springs, group states, scroll-state and size container queries, and
/// view transitions.
final class MotionPage {

  private static final Container RESIZABLE =
      Container.named("resizable", Container.Type.INLINE_SIZE);

  private static final Group FILE = Group.named("file");

  private MotionPage() {}

  static Page page() {
    return Page.ofDemos(
        "/motion/",
        "Motion",
        "Motion, scroll & responsive",
        "Animations driven by scroll position instead of timers, layouts that respond to their"
            + " container instead of the viewport, and page-to-page transitions. All motion"
            + " respects prefers-reduced-motion.",
        scrollReveal(),
        localScroll(),
        coordinatedScroll(),
        revealOnce(),
        stagger(),
        sequence(),
        springs(),
        groupStates(),
        containerQueries(),
        scrollState(),
        viewTransitions());
  }

  private static Demo scrollReveal() {
    return Demo.of("scroll-reveal", "Scroll reveal")
        .summary(
            "Each panel animates as it enters the viewport using a view() timeline — the "
                + "animation's progress is the element's scroll position. The reading progress bar "
                + "at the top of the page uses a scroll(root) timeline.")
        .features("animation-timeline: view()", "animation-range: entry", "scroll(root)")
        .example(
            Grid.autoFit(
                    CssLength.rem(12),
                    Demo.tile("Fade in").animation(Animation.enterViewport(Keyframes.FADE_IN)),
                    Demo.tile("Fade up").animation(Animation.enterViewport(Keyframes.FADE_UP)),
                    Demo.tile("Scale in").animation(Animation.enterViewport(Keyframes.SCALE_IN)),
                    Demo.tile("Slide in")
                        .animation(Animation.enterViewport(Keyframes.SLIDE_INLINE)))
                .gap(CssLength.rem(1)))
        .code(
            "div().animation(Animation.enterViewport(Keyframes.FADE_UP));",
            "ScrollProgressBar.of(); // Animation.scrollProgress(...)");
  }

  private static Demo localScroll() {
    var progress =
        Keyframes.named("panel-progress")
            .start(s -> s.inlineSize(CssLength.pct(0)))
            .end(s -> s.inlineSize(CssLength.pct(100)));
    var bar =
        div()
            .ariaHidden(true)
            .sticky()
            .insetBlockStart(CssLength.zero())
            .blockSize(CssLength.rem(0.375))
            .bg(Tokens.ACCENT_PRIMARY)
            .animation(Animation.nearestScroll(progress).range(25, 75).fill(Animation.Fill.BOTH));
    var panel =
        Demo.surface(div(), CssLength.rem(0.75))
            .role(Role.REGION)
            .ariaLabel("Chapter preview")
            .tabIndex(0)
            .blockSize(CssLength.rem(9))
            .overflowY(Overflow.AUTO)
            .child(bar);
    for (var title :
        List.of("Preface", "Chapter one", "Chapter two", "Chapter three", "Epilogue")) {
      panel.child(div().p(CssLength.rem(1)).blockSize(CssLength.rem(8)).text(title));
    }
    return Demo.of("local-scroll", "Local scroll progress")
        .summary(
            "Scroll inside the chapter preview. The line fills between 25% and 75% of this panel’s"
                + " scroll range and reverses on the way back.")
        .features("scroll(nearest block)", "animation-range", "animation-fill-mode")
        .example(panel)
        .code(
            "bar.animation(Animation.nearestScroll(progress)",
            "    .range(25, 75).fill(Animation.Fill.BOTH));");
  }

  private static Demo coordinatedScroll() {
    return Demo.of("named-scroll", "Sibling progress")
        .summary(
            "Scroll either log horizontally. Its progress line lives outside the scrolling region."
                + " Each pair has its own scope, so the two logs can reuse the same name.")
        .features("scroll-timeline", "timeline-scope")
        .example(
            div(
                    log("Checkout log", List.of("Request", "Reserve", "Charge", "Receipt")),
                    log("Payment log", List.of("Charge", "Authorize", "Capture", "Settle")))
                .grid()
                .gap(CssLength.rem(1)))
        .code(
            "var log = ScrollTimeline.named(\"log\");",
            "div(scroller.scrollTimeline(log, TimelineAxis.INLINE),",
            "    bar.animation(Animation.scrollProgress(progress, log))).timelineScope(log);");
  }

  private static TagElement log(String name, List<String> stages) {
    var log = ScrollTimeline.named("log");
    var progress =
        Keyframes.named("log-progress")
            .start(s -> s.inlineSize(CssLength.zero()))
            .end(s -> s.inlineSize(CssLength.pct(100)));
    var source =
        div()
            .role(Role.REGION)
            .ariaLabel(name)
            .tabIndex(0)
            .overflowX(Overflow.AUTO)
            .scrollTimeline(log, TimelineAxis.INLINE)
            .flex()
            .gap(CssLength.rem(1));
    for (var stage : stages) {
      source.child(Demo.tile(stage).flexShrink(0).inlineSize(CssLength.pct(60)));
    }
    var line =
        div()
            .ariaHidden(true)
            .bg(Tokens.ACCENT_PRIMARY)
            .blockSize(CssLength.px(4))
            .animation(Animation.scrollProgress(progress, log));
    return div(p(name), source, line).minInlineSize(CssLength.zero()).timelineScope(log);
  }

  private static Demo revealOnce() {
    return Demo.of("reveal-once", "Reveal once")
        .summary(
            "Scroll-triggered animations: each panel plays a short time-based animation the first "
                + "time it becomes visible, and stays put when scrolled back — unlike the "
                + "scroll-scrubbed reveal above.")
        .features("timeline-trigger: view() cover", "animation-trigger: play-once")
        .example(
            Grid.autoFit(
                    CssLength.rem(12),
                    Demo.tile("Fade up").animation(Animation.revealOnce(Keyframes.FADE_UP)),
                    Demo.tile("Scale in").animation(Animation.revealOnce(Keyframes.SCALE_IN)),
                    Demo.tile("Slide in").animation(Animation.revealOnce(Keyframes.SLIDE_INLINE)))
                .gap(CssLength.rem(1)))
        .code("div().animation(Animation.revealOnce(Keyframes.SCALE_IN));");
  }

  private static Demo stagger() {
    var row = div().flex().flexWrap().gap(CssLength.rem(0.5));
    for (var i = 1; i <= 8; i++) {
      row.child(
          Demo.surface(span().px(CssLength.rem(0.75)).py(CssLength.rem(0.375)), CssLength.px(999))
              .animation(Animation.revealOnce(Keyframes.FADE_UP).staggerBySiblingIndex(60))
              .text("Item " + i));
    }
    return Demo.of("stagger", "Staggered entry")
        .summary("Siblings delay their animation by their own index — no per-item classes.")
        .features("sibling-index()", "animation-delay: calc()")
        .example(row)
        .code("chip.animation(Animation.revealOnce(Keyframes.FADE_UP).staggerBySiblingIndex(60));");
  }

  private static Demo sequence() {
    var lift =
        Keyframes.named("lift")
            .start(s -> s.transform(Transform.translateY(CssLength.zero())))
            .end(s -> s.transform(Transform.translateY(CssLength.rem(-0.75))));
    var land = lift.reversed("land");
    var dip =
        Keyframes.named("dip")
            .start(s -> s.opacity(1))
            .at(50, s -> s.opacity(0.6))
            .end(s -> s.opacity(1));
    var jump =
        Animation.of(lift, CssDuration.ms(300), Easing.easeOut())
            .then(Animation.of(land, CssDuration.ms(500), Easing.easeIn()));
    StyleBlock play =
        s -> s.animation(jump, Animation.of(dip, CssDuration.ms(800), Easing.linear()));
    return Demo.of("animation-sequence", "Animation sequences")
        .summary(
            "Hover or focus the button to lift it, then bring it back down. The fade runs across"
                + " both steps.")
        .features("animation-delay", "parallel animations")
        .example(button().on(State.HOVER, play).on(State.FOCUS_WITHIN, play).text("Lift and land"))
        .code(
            "var land = lift.reversed(\"land\");",
            "var jump = Animation.of(lift, CssDuration.ms(300), Easing.easeOut())",
            "    .then(Animation.of(land, CssDuration.ms(500), Easing.easeIn()));",
            "button().on(State.HOVER, s -> s.animation(jump, fade));");
  }

  private static Demo springs() {
    var row = div().flex().flexWrap().gap(CssLength.rem(1));
    for (var spring :
        List.of(
            Map.entry("Smooth spring", Spring.SMOOTH),
            Map.entry("Snappy spring", Spring.SNAPPY),
            Map.entry("Bouncy spring", Spring.BOUNCY))) {
      row.child(
          Demo.tile(spring.getKey())
              .minInlineSize(CssLength.rem(10))
              .transition(Transition.spring(spring.getValue(), Animatable.TRANSLATE))
              .on(State.HOVER, s -> s.translate(Translation.y(CssLength.rem(-0.75)))));
    }
    return Demo.of("springs", "Spring transitions")
        .summary(
            "Hover a tile. Each spring is solved in closed form at build time and compiled to a "
                + "CSS linear() easing, so the browser plays the overshoot natively. With reduced "
                + "motion the tiles move at once.")
        .features("transition-timing-function: linear()", "prefers-reduced-motion")
        .example(row)
        .code(
            "tile.transition(Transition.spring(Spring.SNAPPY, Animatable.TRANSLATE))",
            "    .on(State.HOVER, s -> s.translate(Translation.y(rem(-0.75))));",
            "var settle = Spring.of(Duration.ofMillis(450), 0.2); // or keep it in the theme:",
            "var ease = new DesignToken.Easing(\"ease-settle\", settle.easing());");
  }

  private static Demo groupStates() {
    var engaged = FILE.anyOf(State.HOVER, State.FOCUS_WITHIN);
    var ink = Transition.of(CssDuration.ms(120), Easing.ease(), Animatable.COLOR);
    var shift = Transition.spring(Spring.SNAPPY, Animatable.TRANSLATE).delay(CssDuration.ms(40));
    var rows = div().flex().flexCol().gap(CssLength.rem(0.5)).maxInlineSize(CssLength.rem(28));
    for (var name : List.of("notes.md", "draft.md", "archive.zip")) {
      rows.child(
          Demo.surface(
                  div()
                      .group(FILE)
                      .flex()
                      .itemsCenter()
                      .justifyBetween()
                      .gap(CssLength.rem(1))
                      .px(CssLength.rem(1))
                      .py(CssLength.rem(0.5)),
                  CssLength.rem(0.75))
              .children(
                  span()
                      .transition(ink, shift)
                      .on(
                          engaged,
                          s ->
                              s.textColor(Tokens.ACCENT_TEXT)
                                  .translate(Translation.x(CssLength.rem(0.375))))
                      .text(name),
                  button()
                      .ariaLabel("Rename " + name)
                      .opacity(0)
                      .on(engaged, s -> s.opacity(1))
                      .text("Rename")));
    }
    return Demo.of("group-states", "Group states")
        .summary(
            "Hover a row, or tab into it: its Rename button appears. The button is styled by the "
                + "state of the row it sits in, with plain CSS and no script.")
        .features(":where()", ":is()", ":focus-within", "transition-delay")
        .example(rows)
        .code(
            "var file = Group.named(\"file\");",
            "var engaged = file.anyOf(State.HOVER, State.FOCUS_WITHIN);",
            "row.group(file);",
            "label.transition(ink, shift).on(engaged, highlight);",
            "rename.opacity(0).on(engaged, s -> s.opacity(1));");
  }

  private static Demo containerQueries() {
    var card =
        Demo.surface(
                div().flex().flexCol().gap(CssLength.rem(0.5)).p(CssLength.rem(1)),
                CssLength.rem(0.75))
            .on(
                RESIZABLE.atLeast(CssLength.rem(28)),
                s -> s.flexRow().itemsCenter().justifyBetween())
            .children(
                span().fontWeight(700).text("Responsive to its container"),
                span().textColor(Tokens.TEXT_MUTED).text("Stacked when narrow, a row when wide."),
                a("/layout/")
                    .textColor(Tokens.TEXT_MUTED)
                    .on(RESIZABLE.atLeast(CssLength.rem(28)), s -> s.textColor(Tokens.TEXT_PRIMARY))
                    .on(State.HOVER, s -> s.textColor(Tokens.ACCENT_TEXT))
                    .text("More layouts"));
    return Demo.of("container-queries", "Container queries")
        .summary(
            "Drag the corner of the dashed box. The card switches layout at 28rem of container "
                + "width, regardless of the viewport.")
        .features("container-type: inline-size", "@container (inline-size >= 28rem)", "resize")
        .example(
            div()
                .container(RESIZABLE)
                .resize(Resize.HORIZONTAL)
                .overflow(Overflow.HIDDEN)
                .minInlineSize(CssLength.rem(14))
                .maxInlineSize(CssLength.pct(100))
                .inlineSize(CssLength.rem(22))
                .p(CssLength.rem(0.75))
                .border(Border.dashed(CssLength.px(2), Tokens.BORDER_SUBTLE))
                .rounded(CssLength.rem(0.75))
                .child(card))
        .code(
            "var resizable = Container.named(\"resizable\", Container.Type.INLINE_SIZE);",
            "div().container(resizable).child(",
            "    card.on(resizable.atLeast(rem(28)), s -> s.flexRow()));");
  }

  private static Demo scrollState() {
    return Demo.of("scroll-state", "Scroll-state queries")
        .summary(
            "Scroll down: the site header gains a translucent, blurred surface and a shadow once "
                + "it is stuck to the top. The carousel highlights the snapped slide the same way.")
        .features(
            "container-type: scroll-state", "scroll-state(stuck: top)", "scroll-state(snapped: x)")
        .example(
            p().textWrap(TextWrap.PRETTY)
                .text(
                    "No scroll listeners: the browser evaluates the query as the sticky element "
                        + "becomes stuck."))
        .code("StickyHeader.of(content); // queries scroll-state(stuck: top)");
  }

  private static Demo viewTransitions() {
    return Demo.of("view-transitions", "View transitions")
        .summary(
            "Navigating between pages cross-fades the document while the brand link and the docs "
                + "banner morph into place. Links are prerendered on hover through speculation "
                + "rules, so transitions start instantly.")
        .features(
            "@view-transition { navigation: auto }",
            "view-transition-class",
            "<script type=speculationrules>")
        .example(
            p().textWrap(TextWrap.PRETTY)
                .children(
                    text("Try it: open the "),
                    a("/").text("overview"),
                    text(", then click the Docs card.")))
        .code(
            "var hero = TransitionKey.of(\"docs-hero\", \"hero-morph\");",
            "heroImage.element(img -> img.transitionKey(hero));",
            "Compiler.forSite().withDocumentStyles(ViewTransition.forKey(hero)",
            "    .timing(CssDuration.ms(420), Easing.easeInOut()).incoming(fade));");
  }
}
