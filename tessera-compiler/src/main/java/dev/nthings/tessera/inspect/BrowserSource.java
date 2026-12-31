package dev.nthings.tessera.inspect;

import dev.nthings.tessera.diagnostic.SourceLocation.CallSite;
import dev.nthings.tessera.document.PageScript;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/// Java calls attached to a specific DOM element. For unknown elements the nearest tracked
/// ancestor, when present, is context only. Browser-created and third-party nodes can look alike.
public record BrowserSource(
    String status,
    @Nullable CallSite application,
    @Nullable CallSite renderer,
    @Nullable CallSite dimensions,
    @Nullable CallSite placement,
    @Nullable CallSite caller,
    @Nullable CallSite placementCaller,
    @Nullable Context context) {
  public record Context(String element, CallSite site) {}

  /// A function for Playwright's locator.evaluate. Reads an element and the document's own Web
  /// Image index in the same browser task.
  public static String script() {
    return "element => (" + reader() + ")().origin(element)";
  }

  /// A function that returns `origin(element)` and `writer(element, match)`, for other scripts.
  static String reader() {
    return PageScript.fromResource("browser-source", BrowserSource.class, "browser-source.js")
        .module();
  }

  public static BrowserSource from(@Nullable Object result) {
    if (!(result instanceof Map<?, ?> fields) || !(fields.get("status") instanceof String status)) {
      throw new IllegalArgumentException("Expected a browser source observation");
    }
    Context context = null;
    if (fields.get("context") instanceof Map<?, ?> parent) {
      var site = site(parent.get("site"));
      if (site != null && parent.get("element") instanceof String element) {
        context = new Context(element, site);
      }
    }
    return new BrowserSource(
        status,
        site(fields.get("application")),
        site(fields.get("renderer")),
        site(fields.get("dimensions")),
        site(fields.get("placement")),
        site(fields.get("caller")),
        site(fields.get("placementCaller")),
        context);
  }

  static @Nullable CallSite site(@Nullable Object value) {
    if (value instanceof Map<?, ?> fields
        && fields.get("line") instanceof Number line
        && fields.get("type") instanceof String type
        && fields.get("member") instanceof String member
        && fields.get("file") instanceof String file) {
      return new CallSite(type, member, file, line.intValue());
    }
    return null;
  }

  public @Nullable String location() {
    var primary = application != null ? application : placement != null ? placement : renderer;
    return primary == null ? null : primary.file() + ":" + primary.line();
  }

  public String toText() {
    var out = new StringBuilder();
    if (application == null && renderer == null && placement == null) {
      out.append("    Unknown Java source\n");
    }
    append(out, "Application", application);
    append(out, "Dimensions", dimensions);
    append(out, "Caller", caller);
    append(out, "Placement", placement);
    append(out, "Placed by", placementCaller);
    append(out, "Renderer", renderer);
    if (context != null) {
      append(out, "Ancestor " + context.element() + " (context only)", context.site());
    }
    return out.toString();
  }

  static void append(StringBuilder out, String role, @Nullable CallSite site) {
    if (site != null) {
      out.append("    ")
          .append(role)
          .append("  ")
          .append(site.file())
          .append(':')
          .append(site.line())
          .append("  ")
          .append(site.member())
          .append('\n');
    }
  }
}
