package dev.nthings.tessera.cli;

import com.microsoft.playwright.Locator;
import java.util.List;
import org.jspecify.annotations.Nullable;

/// A single layout read for a group of matches. Preserve subpixel positions in the JSON output.
record LayoutReport(
    int viewportWidth, int pageOverflowX, List<Box> boxes, @Nullable EdgeSpread edgeSpread) {
  record EdgeSpread(int count, double left, double right, double top, double bottom) {}

  record Box(
      String element,
      @Nullable String label,
      @Nullable String source,
      boolean hasBox,
      double x,
      double y,
      double width,
      double height,
      int overflowX,
      int overflowY) {}

  static LayoutReport measure(Locator target) {
    var result =
        target.evaluateAll(
            """
            elements => {
              const root = document.documentElement;
              const overflowX = e => Math.max(0, e.scrollWidth - e.clientWidth);
              const boxes = elements.map(e => {
                const {x, y, width, height} = e.getBoundingClientRect();
                return {
                  element: e.localName + (e.id ? '#' + e.id : ''),
                  label: e.getAttribute('aria-label'),
                  source: e.getAttribute('data-src'),
                  hasBox: e.getClientRects().length > 0, x, y, width, height,
                  overflowX: overflowX(e), overflowY: Math.max(0, e.scrollHeight - e.clientHeight)
                };
              });
              const drawn = boxes.filter(box => box.hasBox);
              function spread(read) {
                let min = Infinity, max = -Infinity;
                for (const box of drawn) {
                  const value = read(box);
                  min = Math.min(min, value);
                  max = Math.max(max, value);
                }
                return max - min;
              }
              const edgeSpread = drawn.length < 2 ? null : {
                count: drawn.length,
                left: spread(b => b.x), right: spread(b => b.x + b.width),
                top: spread(b => b.y), bottom: spread(b => b.y + b.height)
              };
              return JSON.stringify({
                viewportWidth: root.clientWidth, pageOverflowX: overflowX(root), boxes, edgeSpread
              });
            }
            """);
    return Catalog.JSON.fromJson((String) result, LayoutReport.class);
  }

  String toText() {
    var out =
        new StringBuilder("  viewport ")
            .append(viewportWidth)
            .append("px, page overflow X ")
            .append(pageOverflowX)
            .append("px\n");
    if (edgeSpread != null) {
      out.append("  edge spread across ")
          .append(edgeSpread.count)
          .append(" boxes (px): left ")
          .append(edgeSpread.left)
          .append(", right ")
          .append(edgeSpread.right)
          .append(", top ")
          .append(edgeSpread.top)
          .append(", bottom ")
          .append(edgeSpread.bottom)
          .append('\n');
    }
    for (var box : boxes) {
      out.append("  ").append(box.element);
      if (box.label != null) {
        out.append(" ").append(box.label);
      }
      if (box.hasBox) {
        out.append(" at (")
            .append(box.x)
            .append(", ")
            .append(box.y)
            .append(") ")
            .append(box.width)
            .append(" × ")
            .append(box.height)
            .append("px, overflow X ")
            .append(box.overflowX)
            .append(" Y ")
            .append(box.overflowY)
            .append("px");
      } else {
        out.append(" no box");
      }
      if (box.source != null) {
        out.append("  ").append(box.source);
      }
      out.append('\n');
    }
    return out.toString();
  }
}
