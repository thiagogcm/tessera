package dev.nthings.tessera.cli.browser;

import com.microsoft.playwright.Locator;
import dev.nthings.tessera.cli.protocol.Packaged;
import dev.nthings.tessera.inspect.BrowserSource;
import java.util.List;
import java.util.Map;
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

  private static final String OVERFLOW =
      """
      e => ({
        overflowX: Math.max(0, e.scrollWidth - e.clientWidth),
        overflowY: Math.max(0, e.scrollHeight - e.clientHeight)
      })
      """;

  // Let the browser apply scrollport and ancestor clips, including transforms and the top layer.
  // The un-clipped viewport test distinguishes a box below the fold from a clipped child.
  static Map<?, ?> viewport(Locator target, int timeoutMs) {
    return (Map<?, ?>)
        target.evaluate(
            """
            (e, timeout) => new Promise((resolve, reject) => {
              const overflow = /* overflow */;
              const offset = node => ({x:node.scrollLeft, y:node.scrollTop, ...overflow(node)});
              const observer = new IntersectionObserver(([entry]) => {
                observer.disconnect();
                const {boundingClientRect: box, rootBounds: root, intersectionRect: seen} = entry;
                const width = Math.max(0, Math.min(root.right, box.right) - Math.max(root.left, box.left));
                const height = Math.max(0, Math.min(root.bottom, box.bottom) - Math.max(root.top, box.top));
                const intersectsViewport = width > 0 && height > 0;
                const containers = [];
                for (let node = e.parentElement; node && node !== document.scrollingElement;
                     node = node.parentElement) {
                  const style = getComputedStyle(node);
                  if (style.overflowX !== 'visible' || style.overflowY !== 'visible') {
                    containers.push(offset(node));
                  }
                }
                resolve({
                  bounds: {x:box.x, y:box.y, width:box.width, height:box.height},
                  intersectsViewport,
                  clipped: intersectsViewport && (seen.width < width || seen.height < height),
                  inViewport: seen.width > 0 && seen.height > 0 && getComputedStyle(e).visibility === 'visible',
                  intersection: {x:seen.x, y:seen.y, width:seen.width, height:seen.height},
                  scroll: {page:offset(document.scrollingElement), target:offset(e), containers}
                });
                clearTimeout(timer);
              });
              const timer = setTimeout(() => { observer.disconnect(); reject(); }, timeout);
              observer.observe(e);
            })
            """
                .replace("/* overflow */", OVERFLOW),
            timeoutMs);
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
              const overflow = /* overflow */;
              // Limit uniqueness checks and structural walks to the proposed follow-ups.
              const boxes = elements.map((e, index) => {
                const {x, y, width, height} = e.getBoundingClientRect();
                const origin = source(e);
                return {
                  element: e.localName + (e.id ? '#' + e.id : ''),
                  label: e.getAttribute('aria-label'),
                  origin, selector: index < 3 ? selector(e) : null,
                  hasBox: e.getClientRects().length > 0, x, y, width, height,
                  ...overflow(e)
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
                viewportWidth: root.clientWidth, pageOverflowX: overflow(root).overflowX, boxes, edgeSpread
              });
            }
            """
                .replace("/* overflow */", OVERFLOW)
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
