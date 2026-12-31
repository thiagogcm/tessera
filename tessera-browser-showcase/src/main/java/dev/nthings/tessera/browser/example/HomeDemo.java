package dev.nthings.tessera.browser.example;

import static dev.nthings.tessera.core.Elements.h1;
import static dev.nthings.tessera.core.Elements.p;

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

/// The home page's counter with shared component styling and a live-animated meter, beside a second
/// root that only holds a field.
final class HomeDemo {
  private final TagElement name = Forms.input("name", InputType.TEXT);
  private int count;
  private boolean badge;
  private int liveMeter;

  static BrowserRoot mount(String host) {
    return BrowserRoot.mount(host, new HomeDemo()::view);
  }

  static BrowserRoot mountNotes(String host) {
    return BrowserRoot.mount(
        host,
        _ ->
            LiveContent.of(
                Field.of("Notes", Forms.input("notes", InputType.TEXT))
                    .hint("An independent mounted root")));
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
