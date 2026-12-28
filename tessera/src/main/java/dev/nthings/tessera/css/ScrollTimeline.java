package dev.nthings.tessera.css;

/// A named scroll progress source, scoped to a subtree with [Styled#timelineScope]. Supply a local
/// name without the leading `--`, just as for [Anchor].
public record ScrollTimeline(String name) implements CssValue {
  public ScrollTimeline {
    CssIdent.requireCustom(name);
  }

  public static ScrollTimeline named(String name) {
    return new ScrollTimeline(name);
  }

  @Override
  public String toCss() {
    return "--" + name;
  }
}
