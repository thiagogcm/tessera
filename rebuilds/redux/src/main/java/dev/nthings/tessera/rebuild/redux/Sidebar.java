package dev.nthings.tessera.rebuild.redux;

import module java.base;
import module dev.nthings.tessera.compiler;

import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.*;

final class Sidebar {
  private Sidebar() {}

  static TagElement docsNav(String currentPath) {
    var list = ul().listStyleNone().p(zero()).m(zero());
    for (var node : Catalog.SIDEBAR) {
      list.child(item(node, currentPath, 1));
    }
    return nav()
        .ariaLabel("Docs sidebar")
        .overflowY(Overflow.AUTO)
        .p(rem(0.5))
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
    var nested = ul().listStyleNone().p(zero()).m(zero());
    for (var child : category.items()) {
      nested.child(item(child, currentPath, level + 1));
    }
    var block =
        details()
            .child(summary(category.label()).fontWeight(600).cursor(Cursor.POINTER))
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
            .px(rem(0.75))
            .py(rem(0.375))
            .rounded(rem(0.4))
            .textDecorationNone()
            .textColor(current ? Tokens.ACCENT_TEXT : Tokens.TEXT_PRIMARY)
            .fontSize(rem(0.9));
    if (current) {
      anchor.ariaCurrent(AriaCurrent.PAGE).bg(Tokens.SURFACE_SUBTLE);
    }
    if (level > 1) {
      anchor.ms(rem(0.5));
    }
    return anchor;
  }
}
