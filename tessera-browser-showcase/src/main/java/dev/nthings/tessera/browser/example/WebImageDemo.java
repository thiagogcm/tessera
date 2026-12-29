package dev.nthings.tessera.browser.example;

import static dev.nthings.tessera.core.Elements.h1;
import static dev.nthings.tessera.core.Elements.p;

import dev.nthings.tessera.browser.BrowserEntry;
import dev.nthings.tessera.browser.BrowserRoot;
import dev.nthings.tessera.browser.BrowserServices;
import dev.nthings.tessera.browser.LiveContent;
import dev.nthings.tessera.browser.LiveContext;
import dev.nthings.tessera.browser.LiveElement;
import dev.nthings.tessera.components.Badge;
import dev.nthings.tessera.components.Button;
import dev.nthings.tessera.components.Field;
import dev.nthings.tessera.components.Forms;
import dev.nthings.tessera.components.Variant;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.InputType;
import dev.nthings.tessera.core.Role;
import dev.nthings.tessera.core.Scope;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.core.ViewContext;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.ScopeStyle;
import dev.nthings.tessera.css.Tokens;
import dev.nthings.tessera.css.Tone;
import java.util.Map;

/// The showcase's main entry point: every view the published pages mount, plus the home page's
/// counter with shared component styling and a live-animated meter.
public final class WebImageDemo {

  private int count;
  private boolean badge;
  private int liveMeter;
  private final TagElement name = Forms.input("name", InputType.TEXT);

  private WebImageDemo() {}

  /// Mounts the hosts the page declares for this entry; see [BrowserEntry].
  public static void main(String[] args) {
    var home = new WebImageDemo();
    var activity = new ActivityLog();
    var lifetime = new LifetimeDemo(activity);
    var closure = new ClosureDemo(activity);
    var scheduling = new SchedulingDemo();
    BrowserEntry.start(
        args,
        Map.ofEntries(
            Map.entry(
                "broken",
                host ->
                    BrowserRoot.mount(
                        host,
                        _ -> {
                          throw new IllegalStateException("Simulated initial render failure");
                        })),
            Map.entry("app", host -> BrowserRoot.mount(host, home::view)),
            Map.entry(
                "notes",
                host ->
                    BrowserRoot.mount(
                        host,
                        _ ->
                            LiveContent.of(
                                Field.of("Notes", Forms.input("notes", InputType.TEXT))
                                    .hint("An independent mounted root")))),
            Map.entry("forms", ControlledFormDemo::mount),
            Map.entry("defaults", DefaultsDemo::mount),
            Map.entry("shipping", ShippingDemo::mount),
            Map.entry("lists", KeyedListDemo::mount),
            Map.entry("tabs", TabsDemo::mount),
            Map.entry("dialogs", DialogDemo::mount),
            Map.entry("compose", ComposeDemo::mount),
            Map.entry("search", SearchDemo::mount),
            Map.entry("monitor", ServiceDemo::mount),
            Map.entry("build", BuildDemo::mount),
            Map.entry("waterfall", WaterfallDemo::mount),
            Map.entry("events", EventsDemo::mount),
            Map.entry("services", ServicesDemo::mount),
            Map.entry("threads", ThreadsDemo::mount),
            Map.entry("activity", activity::mount),
            Map.entry("lifetime", lifetime::mount),
            Map.entry("toolbar", lifetime::mountToolbar),
            Map.entry("closure", closure::mount),
            Map.entry("schedule", scheduling::mount),
            Map.entry("handoff", HandoffDemo::mount),
            Map.entry("collisions", CollisionsDemo::mount),
            // Claims the id of the page's footer in its first render.
            Map.entry(
                "claim",
                host ->
                    BrowserRoot.mount(
                        host,
                        _ ->
                            LiveContent.of(
                                p().id(ElementRef.page("page-footer")).text("Claimed footer"))))));
  }

  private LiveContent view(LiveContext context) {
    var root = context.root();
    return LiveElement.of(
            Elements.main()
                .flex()
                .flexCol()
                .gap(Tokens.SPACE_4)
                .p(Tokens.SPACE_6)
                .maxInlineSize(CssLength.rem(36))
                .children(
                    h1().text("Java in the browser"),
                    count % 2 == 0
                        ? Field.of("Name", name).hint("Rendered by shared Java components")
                        : Field.of("Name", name).error("Enter a name"),
                    new Counter(count),
                    badge ? Badge.of("Saved").tone(Tone.SUCCESS) : Elements.empty()))
        .child(Ui.button("Increment", root.update(() -> count++)))
        .child(Ui.button("Show badge", root.update(() -> badge = true)))
        // A value that changes every frame, declared live so it never produces a new rule.
        .child(
            Elements.div()
                .role(Role.PROGRESSBAR)
                .ariaLabel("Upload progress")
                .live(style -> style.inlineSize(CssLength.px(liveMeter)))
                .blockSize(CssLength.px(4))
                .bg(Tokens.ACCENT_PRIMARY))
        .child(Ui.button("Animate progress", () -> animate(root.services(), 120)))
        .child(Ui.button(Button.of("Unmount").variant(Variant.OUTLINE), root::close));
  }

  /// Advances the live meter once per frame for `frames` frames.
  private void animate(BrowserServices services, int frames) {
    if (frames > 0) {
      services.frame(() -> {
        liveMeter++;
        animate(services, frames - 1);
      });
    }
  }

  private record Counter(int value) implements Scope {
    @Override
    public void configureScope(ScopeStyle scope) {
      scope.root(style -> style.fontWeight(value % 2 == 0 ? 600 : 400));
    }

    @Override
    public TagElement expand(ViewContext context) {
      return p().id(ElementRef.scoped("value")).role(Role.STATUS).text("Count: " + value);
    }
  }
}
