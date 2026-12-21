package dev.nthings.tessera.compiler;

import dev.nthings.tessera.compiler.BundlePublication.File;
import dev.nthings.tessera.core.HtmlTag;
import dev.nthings.tessera.document.PageScript;
import dev.nthings.tessera.internal.foundation.Fnv1a64;
import dev.nthings.tessera.internal.view.LinkedNode;
import dev.nthings.tessera.internal.view.LinkedNode.Tag;
import dev.nthings.tessera.internal.view.LinkedNode.Text;
import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.owasp.encoder.Encode;

/// Encodes a linked document for the HTML output boundary.
final class HtmlWriter {

  private static final Pattern SCRIPT_CLOSE = Pattern.compile("</script", Pattern.CASE_INSENSITIVE);
  private static final Pattern STYLE_CLOSE = Pattern.compile("</style", Pattern.CASE_INSENSITIVE);

  private HtmlWriter() {}

  /// The stylesheet and behavior modules shared by the pages of one compilation, hashed and encoded
  /// once: under external output each file is an [Asset] at a content-hashed path, which every page
  /// painted with these resources links.
  static final class Resources {
    private final String css;
    // Null for inline output.
    private final @Nullable Asset stylesheet;
    private final Map<PageScript, Asset> modules = new LinkedHashMap<>();
    private final Map<String, String> entryPaths = new LinkedHashMap<>();
    private final List<Asset> vendored = new ArrayList<>();

    /// Resources for `css` and every module in `behaviors`, in order; a repeated behavior is
    /// encoded once.
    Resources(String css, OutputMode outputMode, Iterable<PageScript> behaviors) {
      this.css = css;
      var moduleBase = ScriptModules.base(outputMode);
      for (var module : ScriptModules.imported(behaviors)) {
        var directory = ScriptModules.directory(moduleBase, module);
        entryPaths.put(module.name(), directory + module.entry());
        for (var file : module.files()) {
          vendored.add(
              new Asset(
                  OutputPath.of(directory + file.path()), file.contentType(), file.contentView()));
        }
      }
      switch (outputMode) {
        case OutputMode.External(var base) -> {
          stylesheet = Asset.text(stylesheetPath(base, css), css);
          for (var behavior : behaviors) {
            modules.computeIfAbsent(behavior, b -> Asset.text(scriptPath(base, b), b.module()));
          }
        }
        case OutputMode.Inline() -> stylesheet = null;
      }
    }

    /// The files the pages link: under external output the stylesheet, then each module in
    /// first-use order; then, in any mode, each vendored module the scripts import.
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
      return ScriptModules.importMap(behaviors, entryPaths);
    }

    /// The path of `behavior`'s module, which must be one these resources were built with.
    private String moduleHref(PageScript behavior) {
      return Objects.requireNonNull(modules.get(behavior), behavior.id()).path().value();
    }
  }

  /// Paints the document envelope and linked nodes. Under external output the stylesheet and
  /// `behaviors` are linked at the paths of `resources`' assets.
  static String emit(
      PageDocument doc,
      List<LinkedNode<String>> bodyNodes,
      List<LinkedNode<String>> headNodes,
      Resources resources,
      List<FontFace> preloads,
      List<PageScript> behaviors,
      @Nullable File bootstrap,
      @Nullable String speculationRules,
      @Nullable URI canonicalUrl) {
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
    if (canonicalUrl != null) {
      out.append("<link rel=\"canonical\" href=\"")
          .append(Encode.forHtmlAttribute(canonicalUrl.toASCIIString()))
          .append("\">\n");
    }
    if (speculationRules != null) {
      out.append("<script type=\"speculationrules\">")
          .append(inlineModule(speculationRules))
          .append("</script>\n");
    }
    // Precedes every module script, as an import map must.
    var importMap = resources.importMap(behaviors);
    if (importMap != null) {
      out.append("<script type=\"importmap\">")
          .append(inlineModule(importMap))
          .append("</script>\n");
    }
    for (var head : headNodes) {
      writeNode(head, out);
      out.append('\n');
    }

    for (var font : preloads) {
      out.append(font.preloadLink()).append('\n');
    }
    var stylesheet = resources.stylesheet;
    if (stylesheet == null) {
      out.append("<style>\n");
      out.append(resources.css);
      out.append("</style>\n");
      for (var behavior : behaviors) {
        out.append("<script type=\"module\">\n");
        out.append(inlineModule(behavior.module()));
        out.append("\n</script>\n");
      }
    } else {
      out.append("<link rel=\"stylesheet\" href=\"");
      out.append(Encode.forHtmlAttribute(stylesheet.path().value()));
      out.append("\">\n");
      for (var behavior : behaviors) {
        out.append("<script type=\"module\" src=\"");
        out.append(Encode.forHtmlAttribute(resources.moduleHref(behavior)));
        out.append("\"></script>\n");
      }
    }

    if (bootstrap != null) {
      out.append("<script type=\"module\" src=\"")
          .append(Encode.forHtmlAttribute(bootstrap.asset().path().value()))
          .append("\" integrity=\"")
          .append(Encode.forHtmlAttribute(bootstrap.integrity()))
          .append("\" crossorigin=\"anonymous\"></script>\n");
    }
    out.append("</head>\n<body>\n");
    for (var node : bodyNodes) {
      writeNode(node, out);
    }
    out.append("\n</body>\n</html>\n");
    return out.toString();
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

  /// Keeps a module containing a literal end tag from closing the script element.
  private static String inlineModule(String module) {
    return SCRIPT_CLOSE.matcher(module).replaceAll(Matcher.quoteReplacement("<\\/script"));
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
            writeRawText(tag.children(), STYLE_CLOSE, "<\\/style", out);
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

  /// Writes the text of a raw-text element such as `<style>` unencoded, escaping only a literal end
  /// tag that would close the element.
  private static void writeRawText(
      List<LinkedNode<String>> nodes, Pattern close, String escaped, StringBuilder out) {
    for (var node : nodes) {
      switch (node) {
        case Text(var content) ->
            out.append(close.matcher(content).replaceAll(Matcher.quoteReplacement(escaped)));
        case LinkedNode.Group<String> group -> writeRawText(group.children(), close, escaped, out);
        default -> writeNode(node, out);
      }
    }
  }
}
