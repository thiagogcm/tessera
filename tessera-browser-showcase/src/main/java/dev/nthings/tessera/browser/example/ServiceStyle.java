package dev.nthings.tessera.browser.example;

import static dev.nthings.tessera.core.Elements.button;
import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.core.Elements.small;
import static dev.nthings.tessera.css.CssColor.srgb;
import static dev.nthings.tessera.css.CssLength.px;
import static dev.nthings.tessera.css.CssLength.zero;

import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.css.Border;
import dev.nthings.tessera.css.CssColor;
import dev.nthings.tessera.css.Cursor;
import dev.nthings.tessera.css.FontStack;
import dev.nthings.tessera.css.Media;
import dev.nthings.tessera.css.State;

/// The palette, boxes and buttons that every part of the service monitor shares.
final class ServiceStyle {
  static final CssColor BASE = srgb(0x09151d);
  static final CssColor PANEL = srgb(0x112430);
  static final CssColor GRID = srgb(0x2a424e);
  static final CssColor INK = srgb(0xf0f7f9);
  static final CssColor DIM = srgb(0xa7bfca);
  static final CssColor MINT = srgb(0x61e8c7);
  static final CssColor BLUE = srgb(0x7eb5ff);
  static final CssColor GOLD = srgb(0xffc879);
  static final CssColor VIOLET = srgb(0xd0b2ff);
  static final CssColor RED = srgb(0xff9691);

  private ServiceStyle() {}

  static TagElement row() {
    return div().flex().itemsCenter().justifyBetween().flexWrap().gap(px(10));
  }

  /// Small technical text above or beside a reading.
  static TagElement kicker(String text) {
    return small(text)
        .fontFamily(FontStack.Generic.MONOSPACE)
        .fontSize(px(12))
        .letterSpacing(px(1))
        .textColor(DIM);
  }

  /// Draws `content` as one of the monitor's boxes.
  static TagElement box(TagElement content) {
    return content
        .p(px(16))
        .bg(PANEL)
        .border(Border.hairline(GRID))
        .rounded(px(13))
        .minInlineSize(zero());
  }

  static TagElement control(String text) {
    return button(text)
        .attr("type", "button")
        .fontInherit()
        .fontSize(px(14))
        .fontWeight(600)
        .cursor(Cursor.POINTER)
        .rounded(px(8))
        .px(px(13))
        .py(px(8))
        .border(Border.hairline(GRID))
        .bg(PANEL)
        .textColor(INK)
        .on(State.HOVER, s -> s.bg(GRID))
        .on(State.DISABLED, s -> s.opacity(.5).cursor(Cursor.DEFAULT))
        .on(Media.FORCED_COLORS, s -> s.underline());
  }

  /// A button that reads as a link inside a table or a list of counts.
  static TagElement linkButton(IntoElement content) {
    return button(content)
        .attr("type", "button")
        .cursor(Cursor.POINTER)
        .fontInherit()
        .bg(PANEL)
        .textColor(MINT)
        .border(Border.hairline(GRID))
        .rounded(px(4))
        .underline()
        .p(px(2))
        .on(State.FOCUS_VISIBLE, s -> s.outline(Border.solid(px(2), INK)));
  }
}
