package dev.nthings.tessera.compiler;

import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.asset.OutputPath;
import dev.nthings.tessera.core.HtmlTag;
import dev.nthings.tessera.document.PageScript;
import dev.nthings.tessera.document.ScriptModule;
import dev.nthings.tessera.internal.css.StyleSheet;
import dev.nthings.tessera.internal.document.DocumentTree;
import dev.nthings.tessera.internal.foundation.Fnv1a64;
import dev.nthings.tessera.internal.view.DiagnosticSink;
import dev.nthings.tessera.internal.view.LinkedNode;
import dev.nthings.tessera.internal.view.LinkedNode.Tag;
import dev.nthings.tessera.internal.view.LinkedNode.Text;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;
import java.util.zip.GZIPOutputStream;
import org.jspecify.annotations.Nullable;
import org.owasp.encoder.Encode;

/// Encodes a linked document for the HTML output boundary.
final class HtmlWriter {

  private static final Pattern STYLE_CLOSE = Pattern.compile("</(style)", Pattern.CASE_INSENSITIVE);

  private HtmlWriter() {}

  /// The stylesheet and modules shared by the pages of one compilation, hashed and encoded once.
  /// Under external output each file is an [Asset] at a content-hashed path, which every page
  /// painted with these resources links; under inline output the page holds them.
  static final class Resources {
    private final String css;
    // Null for inline output.
    private final @Nullable Asset stylesheet;
    private final Map<PageScript, Asset> modules = new LinkedHashMap<>();

    /// The import map entries of each vendored module.
    private final Map<ScriptModule, Map<String, String>> specifiers = new LinkedHashMap<>();

    private final List<Asset> vendored = new ArrayList<>();

    private Resources(String css, @Nullable Asset stylesheet) {
      this.css = css;
      this.stylesheet = stylesheet;
    }

    /// The published resources for `css` and every module in `behaviors`, in order; a repeated
    /// behavior is encoded once.
    static Resources external(
        String css, OutputMode.External output, Collection<PageScript> behaviors) {
      var base = output.assetBase();
      var resources = new Resources(css, Asset.text(stylesheetPath(base, css), css));
      for (var module : ScriptModules.imported(behaviors)) {
        var directory = ScriptModules.directory(base, module);
        resources.specifiers.put(module, Map.of(module.name(), directory + module.entry()));
        for (var file : module.files()) {
          resources.vendored.add(
              new Asset(
                  OutputPath.of(directory + file.path()), file.contentType(), file.content()));
        }
      }
      for (var behavior : behaviors) {
        resources.modules.computeIfAbsent(
            behavior, b -> Asset.text(scriptPath(base, b), b.module()));
      }
      return resources;
    }

    /// The resources one page holds itself. Reports a vendored module it cannot embed to
    /// `reporter`.
    static Resources inline(String css, Collection<PageScript> behaviors, DiagnosticSink reporter) {
      var resources = new Resources(css, null);
      for (var module : ScriptModules.imported(behaviors)) {
        resources.specifiers.put(module, EmbeddedModule.specifiers(module, reporter));
      }
      return resources;
    }

    /// The files the pages link: the stylesheet, each module in first-use order, then the files of
    /// each vendored module the scripts import. Inline output links none.
    List<Asset> assets() {
      var assets = new ArrayList<Asset>(modules.size() + vendored.size() + 1);
      var linked = stylesheet;
      if (linked != null) {
        assets.add(linked);
        assets.addAll(modules.values());
      }
      assets.addAll(vendored);
      return assets;
    }

    /// The import map resolving the vendored modules `behaviors` import, or null for none.
    @Nullable String importMap(List<PageScript> behaviors) {
      return ScriptModules.importMap(behaviors, specifiers);
    }

    /// The path of `behavior`'s module, which must be one these resources were built with.
    private String moduleHref(PageScript behavior) {
      return Objects.requireNonNull(modules.get(behavior), behavior.id()).path().value();
    }
  }

  /// Paints the document envelope and linked nodes of `page` with `resources`: its own for a
  /// standalone page, or the shared ones of a site. Under external output the page links their
  /// assets. Under inline output it holds them and the resources of its Wasm bundles.
  static String emit(
      PreparedPage page,
      Resources resources,
      @Nullable Asset icon,
      List<FontFace> preloads,
      @Nullable String speculationRules) {
    var doc = page.document();
    var behaviors = page.scripts();
    var bootstrap = page.bundleBootstrap();
    var out = new StringBuilder(4096);
    out.append("<!doctype html>\n<html lang=\"");
    out.append(Encode.forHtmlAttribute(doc.lang().toLanguageTag()));
    out.append("\">\n<head>\n<meta charset=\"utf-8\">\n");
    out.append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">\n");
    // rem layouts follow the OS text size, not only the browser's.
    out.append("<meta name=\"text-scale\" content=\"scale\">\n");
    out.append("<title>");
    out.append(Encode.forHtmlContent(doc.title()));
    out.append("</title>\n");
    var description = doc.description();
    if (description != null) {
      out.append("<meta name=\"description\" content=\"")
          .append(Encode.forHtmlAttribute(description))
          .append("\">\n");
    }
    var seo = doc.seo();
    if (!seo.indexable() || !seo.followLinks()) {
      out.append("<meta name=\"robots\" content=\"")
          .append(seo.indexable() ? "index" : "noindex")
          .append(seo.followLinks() ? ", follow" : ", nofollow")
          .append("\">\n");
    }
    var canonicalUrl = page.canonicalUrl();
    if (canonicalUrl != null) {
      out.append("<link rel=\"canonical\" href=\"")
          .append(Encode.forHtmlAttribute(canonicalUrl.toASCIIString()))
          .append("\">\n");
    }
    if (speculationRules != null) {
      writeScript(speculationRules, "speculationrules", out);
    }
    // Before every module script, which it resolves the imports of.
    var importMap = resources.importMap(behaviors);
    if (importMap != null) {
      writeScript(importMap, "importmap", out);
    }
    for (var head : page.headNodes()) {
      writeNode(head, out);
      out.append('\n');
    }

    if (icon != null) {
      out.append("<link rel=\"icon\" type=\"")
          .append(Encode.forHtmlAttribute(icon.contentType()))
          .append("\" href=\"")
          .append(Encode.forHtmlAttribute(icon.path().value()))
          .append("\">\n");
    }
    for (var font : preloads) {
      out.append(font.preloadLink()).append('\n');
    }
    var stylesheet = resources.stylesheet;
    if (stylesheet == null) {
      out.append("<style>\n");
      out.append(escapeStyle(resources.css));
      out.append("</style>\n");
      for (var behavior : behaviors) {
        openModule(behavior, out).append('>');
        out.append(DocumentTree.Raw.escapeScript(behavior.module())).append("</script>\n");
      }
      if (bootstrap != null) {
        writeScript(bootstrap.asset().textContent(), "module", out);
      }
    } else {
      // Exactly the rule, since the bundle policy allows it by hash.
      out.append("<style>").append(StyleSheet.PAGE_TRANSITION).append("</style>\n");
      out.append("<link rel=\"stylesheet\" href=\"");
      out.append(Encode.forHtmlAttribute(stylesheet.path().value()));
      out.append("\">\n");
      for (var behavior : behaviors) {
        openModule(behavior, out).append(" src=\"");
        out.append(Encode.forHtmlAttribute(resources.moduleHref(behavior)));
        out.append("\"></script>\n");
      }
      if (bootstrap != null) {
        out.append("<script type=\"module\" src=\"")
            .append(Encode.forHtmlAttribute(bootstrap.asset().path().value()))
            .append("\" integrity=\"")
            .append(Encode.forHtmlAttribute(bootstrap.integrity()))
            .append("\" crossorigin=\"anonymous\"></script>\n");
      }
    }
    out.append("</head>\n<body>\n");
    for (var node : page.bodyNodes()) {
      writeNode(node, out);
    }
    if (stylesheet == null) {
      // Last, so the browser shows the page before it parses megabytes of text.
      for (var resource : page.bundleAssets()) {
        if (bootstrap == null || !resource.path().equals(bootstrap.asset().path())) {
          writeEmbedded(resource, out);
        }
      }
    }
    out.append("\n</body>\n</html>\n");
    return out.toString();
  }

  /// Writes the start of `behavior`'s script tag, up to its `src`. A module runs after parsing by
  /// default, so one that blocks rendering is also `async`, which runs it once it loads.
  private static StringBuilder openModule(PageScript behavior, StringBuilder out) {
    return out.append("<script type=\"module\"")
        .append(behavior.blocksRendering() ? " async blocking=\"render\"" : "");
  }

  private static void writeScript(String source, String type, StringBuilder out) {
    out.append(DocumentTree.Raw.script(type, source).html()).append('\n');
  }

  /// Writes `resource` as a data block the bootstrap finds by its URL: gzip, then base64.
  private static void writeEmbedded(Asset resource, StringBuilder out) {
    out.append("\n<script type=\"application/gzip\" data-tessera-embedded=\"")
        .append(Encode.forHtmlAttribute(resource.path().value()))
        .append("\" data-tessera-type=\"")
        .append(Encode.forHtmlAttribute(resource.contentType()))
        .append("\">")
        .append(Base64.getEncoder().encodeToString(gzip(resource.content())))
        .append("</script>");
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

  private static String stylesheetPath(String base, String css) {
    return hashedPath(base, "styles", css, ".css");
  }

  private static String scriptPath(String base, PageScript behavior) {
    return hashedPath(
        base + "/scripts", Fnv1a64.sanitizeIdentifier(behavior.id()), behavior.module(), ".js");
  }

  /// `dir/name-<content hash>ext`, so changed files are never served stale from cache.
  static String hashedPath(String dir, String name, String content, String extension) {
    var hash = Fnv1a64.updateChars(Fnv1a64.OFFSET_BASIS, content);
    return dir + "/" + name + "-" + Fnv1a64.toBase36Hash(hash) + extension;
  }

  private static void writeNode(LinkedNode<String> node, StringBuilder out) {
    switch (node) {
      case LinkedNode.Group<String> group ->
          group.children().forEach(child -> writeNode(child, out));
      case Text(var content) -> out.append(Encode.forHtmlContent(content));
      case LinkedNode.Special<String> raw -> out.append(raw.payload());
      case Tag<String> tag -> {
        out.append('<').append(tag.tag().tagName());
        for (var attr : tag.attributes().entrySet()) {
          var value = attr.getValue();
          out.append(' ').append(attr.getKey());
          if (!value.isEmpty()) {
            // Character references survive HTML's line-ending normalization.
            out.append("=\"")
                .append(Encode.forHtmlAttribute(value).replace("\r", "&#13;"))
                .append('"');
          }
        }
        var source = tag.location().source();
        if (source != null && source.emitInHtml()) {
          out.append(" data-src=\"").append(Encode.forHtmlAttribute(source.toString())).append('"');
        }
        out.append('>');

        if (!tag.tag().isVoid()) {
          // HTML consumes one leading line feed after a pre or textarea start tag.
          if ((tag.defaults().text() || tag.tag() == HtmlTag.PRE)
              && firstText(tag.children()) instanceof Text<String> text
              && text.content().startsWith("\n")) {
            out.append('\n');
          }
          if (tag.tag() == HtmlTag.STYLE) {
            // The closing sequence may span text nodes or fragments.
            var css = new StringBuilder();
            writeStyleText(tag.children(), css);
            out.append(escapeStyle(css.toString()));
          } else {
            for (var child : tag.children()) {
              writeNode(child, out);
            }
          }
          out.append("</").append(tag.tag().tagName()).append('>');
        }
      }
    }
  }

  /// The first node holding content, looking through groups, or null if there is none.
  private static @Nullable LinkedNode<String> firstText(List<LinkedNode<String>> nodes) {
    for (var node : nodes) {
      if (node instanceof LinkedNode.Group<String> group) {
        var first = firstText(group.children());
        if (first != null) {
          return first;
        }
      } else {
        return node;
      }
    }
    return null;
  }

  /// `css` for the text of a `<style>` element, which holds it unencoded: only a literal end tag,
  /// which would close the element, is escaped.
  private static String escapeStyle(String css) {
    return STYLE_CLOSE.matcher(css).replaceAll("<\\\\/$1");
  }

  /// Writes the text of a `<style>` element.
  private static void writeStyleText(List<LinkedNode<String>> nodes, StringBuilder out) {
    for (var node : nodes) {
      switch (node) {
        case Text(var content) -> out.append(content);
        case LinkedNode.Group<String> group -> writeStyleText(group.children(), out);
        default -> writeNode(node, out);
      }
    }
  }
}
