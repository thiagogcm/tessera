package dev.nthings.tessera.internal.page;

import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.core.HtmlTag;
import dev.nthings.tessera.document.PageScript;
import dev.nthings.tessera.internal.css.StyleSheet;
import dev.nthings.tessera.internal.document.DocumentPayload;
import dev.nthings.tessera.internal.document.RawHtml;
import dev.nthings.tessera.internal.engine.LinkedNode;
import dev.nthings.tessera.internal.engine.UrlAttributes;
import dev.nthings.tessera.internal.foundation.BasePath;
import dev.nthings.tessera.internal.foundation.Utf8;
import dev.nthings.tessera.internal.resource.BundlePublication;
import dev.nthings.tessera.internal.resource.PageResources;
import dev.nthings.tessera.page.EmbeddedResource;
import dev.nthings.tessera.page.EmbeddedResource.Kind;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.zip.GZIPOutputStream;

/// Writes one linked document as HTML. It records each inline script and style it writes, so the
/// page's policy allows exactly those.
public final class HtmlWriter {

  // The replacement keeps the letter case, since the end tag may be part of a string.
  private static final Pattern SCRIPT_CLOSE =
      Pattern.compile("</(script)", Pattern.CASE_INSENSITIVE);

  /// A `<script` after `<!--` makes HTML skip the next `</script>`, until a `-->`.
  private static final Pattern NESTED_SCRIPT =
      Pattern.compile("<!--(?=[\\s\\S]*<script)", Pattern.CASE_INSENSITIVE);

  private static final Pattern STYLE_CLOSE = Pattern.compile("</(style)", Pattern.CASE_INSENSITIVE);

  private final StringBuilder out = new StringBuilder(4096);
  private final List<String> inlineScripts = new ArrayList<>();
  private final List<String> inlineStyles = new ArrayList<>();
  private final PreparedPage page;
  private final PageResources resources;
  private final SiteHead site;
  private final List<EmbeddedResource> embedded = new ArrayList<>();

  private HtmlWriter(PreparedPage page, PageResources resources, SiteHead site) {
    this.page = page;
    this.resources = resources;
    this.site = site;
  }

  /// Writes the document envelope and linked nodes of `page` with `resources`: its own for a
  /// standalone page, or the shared ones of a site. Under external output the page links their
  /// assets. Under inline output it holds them and the resources of its Wasm bundles.
  public static PageHtml emit(PreparedPage page, PageResources resources, SiteHead site) {
    var writer = new HtmlWriter(page, resources, site);
    writer.writeDocument();
    return new PageHtml(writer.out.toString(), writer.headers(), writer.embedded);
  }

  /// The deployment headers of the written page. Under external output, a page with a bundle gets
  /// the bundle policy. Under inline output, a page that runs any code gets the policy it needs.
  private Map<String, String> headers() {
    var mounted = page.mounts().script() != null;
    var inline = resources.inlineCss() != null;
    if (!mounted && (!inline || page.scripts().isEmpty() && page.workers().isEmpty())) {
      return Map.of();
    }
    return Map.of(
        "Content-Security-Policy",
        inline
            ? BundlePublication.INLINE_CSP
            : BundlePublication.policy(inlineScripts, inlineStyles));
  }

  private void writeDocument() {
    var document = page.document();
    out.append("<!doctype html>\n");
    var root = new ArrayList<>(List.of("lang", document.lang().toLanguageTag()));
    var schemes = page.schemeOrder();
    if (!schemes.isEmpty()) {
      root.addAll(List.of("data-scheme-choices", schemes));
      var first = schemes.substring(0, schemes.indexOf(' '));
      if (!first.equals("system")) {
        root.addAll(List.of("data-color-scheme", first));
      }
    }
    if (!site.basePath().isEmpty()) {
      root.addAll(List.of(BasePath.ATTRIBUTE, site.basePath().value()));
    }
    open("html", root);
    out.append("\n<head>\n<meta charset=\"utf-8\">\n");
    meta("viewport", "width=device-width, initial-scale=1");
    // rem layouts follow the OS text size, not only the browser's.
    meta("text-scale", "scale");
    out.append("<title>");
    HtmlEscape.content(document.title(), out);
    out.append("</title>\n");
    var description = document.description();
    if (description != null) {
      meta("description", description);
    }
    var seo = document.seo();
    if (!seo.indexable() || !seo.followLinks()) {
      meta(
          "robots",
          (seo.indexable() ? "index" : "noindex")
              + (seo.followLinks() ? ", follow" : ", nofollow"));
    }
    var canonicalUrl = page.canonicalUrl();
    if (canonicalUrl != null) {
      link("rel", "canonical", "href", canonicalUrl.toASCIIString());
    }
    var speculationRules = site.speculationRules();
    if (speculationRules != null) {
      writeScript("speculationrules", speculationRules);
      out.append('\n');
    }
    // Before every module script, which it resolves the imports of.
    var importMap = resources.importMap(page.scripts(), page.workers());
    if (importMap != null) {
      writeScript("importmap", importMap);
      out.append('\n');
    }
    for (var head : page.headNodes()) {
      writeNode(head);
      out.append('\n');
    }

    var icon = site.icon();
    if (icon != null) {
      link("rel", "icon", "type", icon.contentType(), "href", icon.url());
    }
    for (var worker : page.workers()) {
      open("script", List.of("type", "application/json", "data-tessera-worker", worker.name()));
      writeScriptBody(worker.name(), resources.workerData(worker));
      out.append('\n');
    }
    for (var font : site.preloads()) {
      link(
          "rel",
          "preload",
          "href",
          font.url(),
          "as",
          "font",
          "type",
          font.contentType(),
          "crossorigin",
          "");
    }
    var inlineCss = resources.inlineCss();
    if (inlineCss != null) {
      writeInlineResources(inlineCss);
    } else {
      writeLinkedResources();
    }
    out.append("</head>\n<body>\n");
    page.bodyNodes().forEach(this::writeNode);
    if (inlineCss != null) {
      // Last, so the browser shows the page before it parses megabytes of text.
      var bootstrap = page.mounts().script();
      for (var resource : page.mounts().generated()) {
        if (bootstrap == null || !resource.path().equals(bootstrap.asset().path())) {
          writeEmbedded(resource);
        }
      }
    }
    out.append("\n</body>\n</html>\n");
  }

  private void writeInlineResources(String css) {
    out.append("<style>");
    writeStyleBody("stylesheet", css, "\n");
    out.append("</style>\n");
    for (var script : page.scripts()) {
      open("script", moduleAttributes(script));
      inlineScripts.add(writeScriptBody(script.id(), script.module()));
      out.append('\n');
    }
    var bootstrap = page.mounts().script();
    if (bootstrap != null) {
      var asset = bootstrap.asset();
      open("script", List.of("type", "module"));
      inlineScripts.add(writeScriptBody(asset.path().value(), asset.textContent()));
      out.append('\n');
    }
  }

  private void writeLinkedResources() {
    out.append("<style>");
    writeStyleBody("page transition", StyleSheet.PAGE_TRANSITION, "");
    out.append("</style>\n");
    for (var path : resources.stylesheets()) {
      link("rel", "stylesheet", "href", path);
    }
    for (var script : page.scripts()) {
      var attributes = moduleAttributes(script);
      attributes.addAll(List.of("src", resources.moduleHref(script)));
      open("script", attributes);
      out.append("</script>\n");
    }
    var bootstrap = page.mounts().script();
    if (bootstrap != null) {
      open(
          "script",
          List.of(
              "type",
              "module",
              "src",
              bootstrap.asset().path().value(),
              "integrity",
              bootstrap.integrity(),
              "crossorigin",
              "anonymous"));
      out.append("</script>\n");
    }
  }

  /// The attributes of `script`'s element. A module runs after parsing by default, so one that
  /// blocks rendering is also `async`, which runs it once it loads.
  private static List<String> moduleAttributes(PageScript script) {
    var attributes = new ArrayList<>(List.of("type", "module"));
    if (script.blocksRendering()) {
      attributes.addAll(List.of("async", "", "blocking", "render"));
    }
    return attributes;
  }

  private void meta(String name, String content) {
    open("meta", List.of("name", name, "content", content));
    out.append('\n');
  }

  private void link(String... attributes) {
    open("link", List.of(attributes));
    out.append('\n');
  }

  /// Writes a start tag whose `attributes` list each name before its value.
  private void open(String tag, List<String> attributes) {
    out.append('<').append(tag);
    for (var i = 0; i < attributes.size(); i += 2) {
      writeAttribute(attributes.get(i), attributes.get(i + 1));
    }
    out.append('>');
  }

  /// Every attribute of the page passes here, so each URL gets the base path once.
  private void writeAttribute(String name, String value) {
    out.append(' ').append(name);
    if (!value.isEmpty()) {
      out.append("=\"");
      HtmlEscape.attribute(UrlAttributes.publish(name, value, site.basePath()), out);
      out.append('"');
    }
  }

  private void writeScript(String type, String source) {
    open("script", List.of("type", type));
    var body = writeScriptBody(type, source);
    if (isGoverned(type)) {
      inlineScripts.add(body);
    }
  }

  /// Whether a content security policy governs an inline script of `type`. Any other type marks a
  /// data block, which the browser never runs.
  private static boolean isGoverned(String type) {
    var name = type.toLowerCase(Locale.ROOT);
    return name.contains("script")
        || name.equals("module")
        || name.equals("importmap")
        || name.equals("speculationrules");
  }

  /// Writes `source`, an embedded resource called `name`, and the end tag. Returns the body as
  /// written.
  private String writeScriptBody(String name, String source) {
    var body = SCRIPT_CLOSE.matcher(source).replaceAll("<\\\\/$1");
    // Only a comment left open at the end hides the tag that closes the script. `<!-->` is closed.
    var open = body.indexOf("<!--", body.lastIndexOf("-->") - 1);
    if (open >= 0) {
      // The escape reads as `<` in JSON and in JavaScript strings, templates and patterns. The raw
      // text of a tagged template keeps the escape, which costs less than losing the page.
      body =
          body.substring(0, open)
              + NESTED_SCRIPT.matcher(body.substring(open)).replaceAll("\\\\u003c!--");
    }
    embedded(Kind.SCRIPT, name, source, body.length());
    out.append(body).append("</script>");
    return body;
  }

  /// Writes `css`, an embedded resource called `name`, after `lead`. Only a literal end tag would
  /// close the style element.
  private void writeStyleBody(String name, String css, String lead) {
    var body = lead + STYLE_CLOSE.matcher(css).replaceAll("<\\\\/$1");
    embedded(Kind.STYLE, name, css, body.length());
    out.append(body);
    inlineStyles.add(body);
  }

  /// Records `source`, written as `written` characters. Script and style escaping inserts only
  /// ASCII backslashes and a generated stylesheet starts with a line feed, so each added character
  /// is one UTF-8 byte.
  private void embedded(Kind kind, String name, String source, int written) {
    var bytes = Utf8.length(source);
    embedded.add(
        new EmbeddedResource(page.file(), kind, name, bytes + written - source.length(), bytes));
  }

  /// Writes `resource` as a data block the bootstrap finds by its URL: gzip, then base64.
  private void writeEmbedded(Asset resource) {
    var encoded = Base64.getEncoder().encodeToString(gzip(resource.content()));
    embedded.add(
        new EmbeddedResource(
            page.file(),
            resource.contentType().equals("application/wasm") ? Kind.WASM : Kind.SCRIPT,
            resource.path().value(),
            encoded.length(),
            resource.byteLength()));
    out.append('\n');
    open(
        "script",
        List.of(
            "type",
            "application/gzip",
            "data-tessera-embedded",
            resource.path().value(),
            "data-tessera-type",
            resource.contentType()));
    out.append(encoded).append("</script>");
  }

  private static byte[] gzip(byte[] content) {
    var compressed = new ByteArrayOutputStream();
    try (var out = new GZIPOutputStream(compressed)) {
      out.write(content);
    } catch (IOException impossible) {
      throw new UncheckedIOException(impossible);
    }
    return compressed.toByteArray();
  }

  private void writeNode(LinkedNode<DocumentPayload> node) {
    switch (node) {
      case LinkedNode.Group<DocumentPayload> group -> group.children().forEach(this::writeNode);
      case LinkedNode.Text(var content) -> HtmlEscape.content(content, out);
      case LinkedNode.Special<DocumentPayload> leaf -> {
        switch (leaf.payload()) {
          case DocumentPayload.Html(var html) -> out.append(RawHtml.publish(html, site.basePath()));
          case DocumentPayload.Script(var type, var source) -> writeScript(type, source);
          case DocumentPayload.MountHost _ ->
              throw new IllegalStateException("A mount host is an element");
        }
      }
      case LinkedNode.Tag<DocumentPayload> tag -> {
        out.append('<').append(tag.tag().tagName());
        tag.attributes().forEach(this::writeAttribute);
        out.append('>');
        if (!tag.tag().isVoid()) {
          writeContent(tag);
          out.append("</").append(tag.tag().tagName()).append('>');
        }
      }
    }
  }

  private void writeContent(LinkedNode.Tag<DocumentPayload> tag) {
    var start = out.length();
    if (tag.tag() == HtmlTag.STYLE) {
      // The closing sequence may span text nodes or fragments.
      tag.children().forEach(this::writeStyleText);
      var css = out.substring(start);
      out.setLength(start);
      writeStyleBody("style", css, "");
      return;
    }
    tag.children().forEach(this::writeNode);
    // HTML drops one line feed after a pre or textarea start tag.
    if ((tag.defaults().text() || tag.tag() == HtmlTag.PRE)
        && out.length() > start
        && out.charAt(start) == '\n') {
      out.insert(start, '\n');
    }
  }

  /// Writes a child of a `<style>` element, whose text is not HTML.
  private void writeStyleText(LinkedNode<DocumentPayload> node) {
    switch (node) {
      case LinkedNode.Text(var content) -> out.append(content);
      case LinkedNode.Group<DocumentPayload> group ->
          group.children().forEach(this::writeStyleText);
      default -> writeNode(node);
    }
  }
}
