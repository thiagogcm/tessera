package dev.nthings.tessera.rebuild.redux;

import static dev.nthings.tessera.core.Elements.a;
import static dev.nthings.tessera.core.Elements.details;
import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.core.Elements.li;
import static dev.nthings.tessera.core.Elements.nav;
import static dev.nthings.tessera.core.Elements.summary;
import static dev.nthings.tessera.core.Elements.ul;

import dev.nthings.tessera.core.AriaCurrent;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.Overflow;
import dev.nthings.tessera.css.Tokens;

final class Sidebar {
  private Sidebar() {}

  static TagElement docsNav(String currentPath) {
    var list = ul().listStyleNone().p(CssLength.zero()).m(CssLength.zero());
    for (var node : Catalog.SIDEBAR) {
      list.child(item(node, currentPath, 1));
    }
    return nav()
        .ariaLabel("Docs sidebar")
        .overflowY(Overflow.AUTO)
        .p(CssLength.rem(0.5))
        .child(list);
  }

  private static TagElement item(Catalog.Node node, String currentPath, int level) {
    return switch (node) {
      case Catalog.Node.Link link -> li(entry(link, currentPath, level));
      case Catalog.Node.Category category -> li(category(category, currentPath, level));
    };
  }

  private static TagElement category(Catalog.Node.Category category, String currentPath, int level) {
    var open = category.contains(currentPath);
    var nested = ul().listStyleNone().p(CssLength.zero()).m(CssLength.zero());
    for (var child : category.items()) {
      nested.child(item(child, currentPath, level + 1));
    }
    var block =
        details()
            .child(summary(category.label()).fontWeight(600).cursor(dev.nthings.tessera.css.Cursor.POINTER))
            .child(nested);
    if (open) {
      block.boolAttr("open");
    }
    return block;
  }

  private static TagElement entry(Catalog.Node.Link link, String currentPath, int level) {
    var current = Catalog.normalize(currentPath).equals(link.href());
    var anchor =
        a(Catalog.href(link.href()), link.label())
            .block()
            .px(CssLength.rem(0.75))
            .py(CssLength.rem(0.375))
            .rounded(CssLength.rem(0.4))
            .textDecorationNone()
            .textColor(current ? Tokens.ACCENT_TEXT : Tokens.TEXT_PRIMARY)
            .fontSize(CssLength.rem(0.9));
    if (current) {
      anchor.ariaCurrent(AriaCurrent.PAGE).bg(Tokens.SURFACE_SUBTLE);
    }
    if (level > 1) {
      anchor.ms(CssLength.rem(0.5));
    }
    return anchor;
  }
}
