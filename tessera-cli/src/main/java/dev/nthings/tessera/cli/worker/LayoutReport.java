package dev.nthings.tessera.cli.worker;

import com.microsoft.playwright.Locator;
import dev.nthings.tessera.cli.reply.Packaged;
import dev.nthings.tessera.inspect.BrowserSource;
import java.util.List;
import org.jspecify.annotations.Nullable;

/// A single layout read for a group of matches. Preserve subpixel positions in the JSON output.
record LayoutReport(
    int viewportWidth, int pageOverflowX, List<Box> boxes, @Nullable EdgeSpread edgeSpread) {
  record EdgeSpread(int count, double left, double right, double top, double bottom) {}

  record Box(
      String element,
      @Nullable String label,
      BrowserSource origin,
      @Nullable String selector,
      boolean hasBox,
      double x,
      double y,
      double width,
      double height,
      int overflowX,
      int overflowY) {
    boolean sameSubject(Box other) {
      return selector != null
          && !selector.startsWith(":root >")
          && selector.equals(other.selector)
          && element.equals(other.element)
          && java.util.Objects.equals(label, other.label)
          && origin.equals(other.origin);
    }
  }

  static LayoutReport measure(Locator target) {
    var result =
        target.evaluateAll(
            """
            elements => {
              const source = /* read Java source */;
              const root = document.documentElement;
              function selector(e) {
                if (e.id && document.querySelectorAll('#' + CSS.escape(e.id)).length === 1) {
                  return '#' + CSS.escape(e.id);
                }
                const label = e.getAttribute('aria-label');
                if (label) {
                  const name = CSS.escape(e.localName) + '[aria-label="' + CSS.escape(label) + '"]';
                  if (document.querySelectorAll(name).length === 1) return name;
                }
                const path = [];
                for (let node = e; node.parentElement; node = node.parentElement) {
                  const position = Array.prototype.indexOf.call(node.parentElement.children, node);
                  path.unshift(':nth-child(' + (position + 1) + ')');
                }
                return [':root', ...path].join(' > ');
              }
              const overflowX = e => Math.max(0, e.scrollWidth - e.clientWidth);
              // Limit uniqueness checks and structural walks to the proposed follow-ups.
              const boxes = elements.map((e, index) => {
                const {x, y, width, height} = e.getBoundingClientRect();
                const origin = source(e);
                return {
                  element: e.localName + (e.id ? '#' + e.id : ''),
                  label: e.getAttribute('aria-label'),
                  origin, selector: index < 3 ? selector(e) : null,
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
            """
                .replace("/* read Java source */", BrowserSource.script()));
    return Packaged.JSON.fromJson((String) result, LayoutReport.class);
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
      out.append('\n').append(box.origin.toText());
    }
    return out.toString();
  }
}
