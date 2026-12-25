import static dev.nthings.tessera.core.Elements.a;
import static dev.nthings.tessera.core.Elements.br;
import static dev.nthings.tessera.core.Elements.code;
import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.core.Elements.em;
import static dev.nthings.tessera.core.Elements.h1;
import static dev.nthings.tessera.core.Elements.h2;
import static dev.nthings.tessera.core.Elements.h3;
import static dev.nthings.tessera.core.Elements.h4;
import static dev.nthings.tessera.core.Elements.h5;
import static dev.nthings.tessera.core.Elements.h6;
import static dev.nthings.tessera.core.Elements.hr;
import static dev.nthings.tessera.core.Elements.img;
import static dev.nthings.tessera.core.Elements.li;
import static dev.nthings.tessera.core.Elements.ol;
import static dev.nthings.tessera.core.Elements.p;
import static dev.nthings.tessera.core.Elements.span;
import static dev.nthings.tessera.core.Elements.strong;
import static dev.nthings.tessera.core.Elements.table;
import static dev.nthings.tessera.core.Elements.tbody;
import static dev.nthings.tessera.core.Elements.td;
import static dev.nthings.tessera.core.Elements.th;
import static dev.nthings.tessera.core.Elements.thead;
import static dev.nthings.tessera.core.Elements.tr;
import static dev.nthings.tessera.core.Elements.u;
import static dev.nthings.tessera.core.Elements.ul;

import dev.nthings.tessera.compiler.Asset;
import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.compiler.PageDocument;
import dev.nthings.tessera.compiler.SiteDefinition;
import dev.nthings.tessera.compiler.SiteRoute;
import dev.nthings.tessera.compiler.SiteWriter;
import dev.nthings.tessera.components.Breadcrumbs;
import dev.nthings.tessera.components.Callout;
import dev.nthings.tessera.components.Link;
import dev.nthings.tessera.components.Prose;
import dev.nthings.tessera.core.DocumentContent;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.css.CssColor;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.Overflow;
import dev.nthings.tessera.css.TextAlign;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/** Rebuild a Confluence page tree from stored ADF fixtures using Tessera. */
public final class Reconstruct {
  private static final Pattern PAGE_ID = Pattern.compile("/pages/(\\d+)");

  private Reconstruct() {}

  public static void main(String[] args) throws Exception {
    if (args.length != 3) {
      throw new IllegalArgumentException("Usage: Reconstruct <fixtures> <site-out> <stats-json>");
    }
    var fixtures = Path.of(args[0]);
    var output = Path.of(args[1]);
    var statsPath = Path.of(args[2]);

    var tree = Json.object(Json.parse(Files.readString(fixtures.resolve("tree.json"))));
    var mediaIndex = Json.object(Json.parse(Files.readString(fixtures.resolve("media-index.json"))));
    var pages = Json.array(tree.get("pages"));

    var byId = new LinkedHashMap<String, Map<String, Object>>();
    var children = new LinkedHashMap<String, List<String>>();
    for (var raw : pages) {
      var page = Json.object(raw);
      var id = Json.string(page.get("id"));
      byId.put(id, page);
      children.putIfAbsent(id, new ArrayList<>());
    }
    for (var page : byId.values()) {
      var parent = Json.string(page.get("parentId"));
      if (parent != null && children.containsKey(parent)) {
        children.get(parent).add(Json.string(page.get("id")));
      }
    }

    var titles = new LinkedHashMap<String, String>();
    for (var page : byId.values()) {
      titles.put(Json.string(page.get("id")), Json.string(page.get("title")));
    }

    var stats = new Stats();
    var routes = new ArrayList<SiteRoute>();
    var assets = new ArrayList<Asset>();
    var publishedMedia = new LinkedHashSet<String>();

    for (var entry : mediaIndex.entrySet()) {
      var media = Json.object(entry.getValue());
      var local = Json.string(media.get("localPath"));
      var file = fixtures.resolve(local);
      if (!Files.isRegularFile(file)) {
        stats.missingMediaFiles++;
        continue;
      }
      var name = file.getFileName().toString();
      assets.add(Asset.of("/media/" + name, Files.readAllBytes(file)));
      publishedMedia.add(entry.getKey());
    }

    var rootId = Json.string(tree.get("rootId"));
    for (var page : byId.values()) {
      var id = Json.string(page.get("id"));
      var title = Json.string(page.get("title"));
      var adf =
          Json.object(Json.parse(Files.readString(fixtures.resolve("adf").resolve(id + ".json"))));
      var renderer = new PageRenderer(id, title, byId, children, titles, mediaIndex, publishedMedia, stats);
      var body = renderer.renderDocument(adf);
      var route = id.equals(rootId) ? "/" : "/pages/" + id;
      routes.add(
          SiteRoute.of(
              route,
              PageDocument.of(title, body).withLang(Locale.forLanguageTag("pt-BR"))));
      stats.pages++;
    }

    var site = SiteDefinition.of(routes.toArray(SiteRoute[]::new)).withAssets(assets);
    var compiled = Compiler.forSite().compile(site);
    Files.createDirectories(output);
    SiteWriter.writeToDirectory(compiled, output);
    Files.createDirectories(statsPath.getParent());
    Files.writeString(statsPath, stats.toJson(), StandardCharsets.UTF_8);
    System.out.println("Wrote " + stats.pages + " pages to " + output);
  }

  static final class Stats {
    int pages;
    int headings;
    int tables;
    int lists;
    int links;
    int images;
    int panels;
    int macros;
    int unknownNodes;
    int missingMedia;
    int missingMediaFiles;
    int rewrittenLinks;
    int externalLinks;
    int headingLevelAdjustments;
    final Map<String, Integer> nodeTypes = new LinkedHashMap<>();
    final Map<String, Integer> unknownTypes = new LinkedHashMap<>();
    final List<String> notes = new ArrayList<>();

    void node(String type) {
      nodeTypes.merge(type, 1, Integer::sum);
    }

    void unknown(String type) {
      unknownNodes++;
      unknownTypes.merge(type, 1, Integer::sum);
    }

    String toJson() {
      var builder = new StringBuilder();
      builder.append("{\n");
      field(builder, "pages", pages, true);
      field(builder, "headings", headings, true);
      field(builder, "tables", tables, true);
      field(builder, "lists", lists, true);
      field(builder, "links", links, true);
      field(builder, "images", images, true);
      field(builder, "panels", panels, true);
      field(builder, "macros", macros, true);
      field(builder, "unknownNodes", unknownNodes, true);
      field(builder, "missingMedia", missingMedia, true);
      field(builder, "missingMediaFiles", missingMediaFiles, true);
      field(builder, "rewrittenLinks", rewrittenLinks, true);
      field(builder, "externalLinks", externalLinks, true);
      field(builder, "headingLevelAdjustments", headingLevelAdjustments, true);
      builder.append("  \"unknownTypes\": ").append(mapJson(unknownTypes)).append(",\n");
      builder.append("  \"nodeTypes\": ").append(mapJson(nodeTypes)).append(",\n");
      builder.append("  \"notes\": [");
      for (int i = 0; i < notes.size(); i++) {
        if (i > 0) {
          builder.append(", ");
        }
        builder.append('"').append(escape(notes.get(i))).append('"');
      }
      builder.append("]\n}\n");
      return builder.toString();
    }

    private static void field(StringBuilder builder, String name, int value, boolean comma) {
      builder.append("  \"").append(name).append("\": ").append(value);
      builder.append(comma ? ",\n" : "\n");
    }

    private static String mapJson(Map<String, Integer> map) {
      var builder = new StringBuilder("{");
      var first = true;
      for (var entry : map.entrySet()) {
        if (!first) {
          builder.append(", ");
        }
        first = false;
        builder.append('"').append(escape(entry.getKey())).append("\": ").append(entry.getValue());
      }
      return builder.append('}').toString();
    }

    private static String escape(String value) {
      return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }
  }

  static final class PageRenderer {
    private final String pageId;
    private final String title;
    private final Map<String, Map<String, Object>> pages;
    private final Map<String, List<String>> children;
    private final Map<String, String> titles;
    private final Map<String, Object> mediaIndex;
    private final Set<String> publishedMedia;
    private final Stats stats;
    private final Set<String> usedIds = new LinkedHashSet<>();
    private final List<String[]> headingIndex = new ArrayList<>();
    private int headingSerial;
    private int lastHeadingLevel;

    PageRenderer(
        String pageId,
        String title,
        Map<String, Map<String, Object>> pages,
        Map<String, List<String>> children,
        Map<String, String> titles,
        Map<String, Object> mediaIndex,
        Set<String> publishedMedia,
        Stats stats) {
      this.pageId = pageId;
      this.title = title;
      this.pages = pages;
      this.children = children;
      this.titles = titles;
      this.mediaIndex = mediaIndex;
      this.publishedMedia = publishedMedia;
      this.stats = stats;
    }

    DocumentContent renderDocument(Map<String, Object> adf) {
      indexHeadings(adf);
      var prose = Prose.of().maxMeasure(CssLength.ch(120));
      // Page titles live in Confluence chrome, not in the ADF body. An extra h1 would
      // make Tessera reject ADF bodies that start at h3.
      prose.child(p(strong(title)));
      for (var child : content(adf)) {
        prose.child(renderBlock(Json.object(child)));
      }
      var article = dev.nthings.tessera.core.Elements.main();
      article.child(navChrome());
      article.child(prose);
      var kids = children.getOrDefault(pageId, List.of());
      if (!kids.isEmpty()) {
        article.child(childNav(kids));
      }
      return article;
    }

    private IntoElement navChrome() {
      var crumbs = new ArrayList<Link>();
      var trail = new ArrayList<String>();
      var current = pageId;
      while (current != null) {
        trail.add(current);
        var page = pages.get(current);
        current = page == null ? null : Json.string(page.get("parentId"));
      }
      for (int i = trail.size() - 1; i >= 0; i--) {
        var id = trail.get(i);
        crumbs.add(new Link(routeFor(id), titles.getOrDefault(id, id)));
      }
      return Breadcrumbs.of(crumbs).label("Árvore");
    }

    private IntoElement childNav(List<String> kids) {
      var list = ul();
      for (var kid : kids) {
        list.child(li(a(routeFor(kid), titles.getOrDefault(kid, kid))));
      }
      return div().child(p("Páginas filhas")).child(list);
    }

    private IntoElement portableToc() {
      var list = ul();
      if (headingIndex.isEmpty()) {
        list.child(li("Nenhum título nesta página."));
      } else {
        for (var entry : headingIndex) {
          list.child(li(a("#" + entry[0], entry[1])));
        }
      }
      return div().child(p("Índice")).child(list);
    }

    private void indexHeadings(Map<String, Object> node) {
      if ("heading".equals(Json.string(node.get("type")))) {
        var label = plainText(node).strip();
        if (label.isEmpty()) {
          label = "Seção";
        }
        var id = Json.string(attrs(node).get("localId"));
        if (id == null || id.isBlank()) {
          headingSerial++;
          id = "heading-" + headingSerial;
        }
        node.put("_renderId", id);
        headingIndex.add(new String[] {id, label});
      }
      for (var child : content(node)) {
        indexHeadings(Json.object(child));
      }
    }

    private String headingId(Map<String, Object> node) {
      var assigned = Json.string(node.get("_renderId"));
      if (assigned != null) {
        return assigned;
      }
      var localId = Json.string(attrs(node).get("localId"));
      return localId;
    }

    private IntoElement renderBlock(Map<String, Object> node) {
      var type = Json.string(node.get("type"));
      stats.node(type);
      return switch (type) {
        case "paragraph" -> renderParagraph(node);
        case "heading" -> renderHeading(node);
        case "bulletList" -> renderList(node, false);
        case "orderedList" -> renderList(node, true);
        case "table" -> renderTable(node);
        case "panel" -> renderPanel(node);
        case "blockquote" -> renderQuote(node);
        case "rule" -> hr();
        case "mediaSingle", "mediaGroup" -> renderMediaBlock(node);
        case "extension", "bodiedExtension", "multiBodiedExtension" -> renderMacro(node);
        case "codeBlock" -> renderCodeBlock(node);
        default -> {
          stats.unknown(type);
          yield fallback(node, type);
        }
      };
    }

    private IntoElement renderParagraph(Map<String, Object> node) {
      var paragraph = p();
      applyAlignment(paragraph, node);
      addInline(paragraph, content(node));
      return paragraph;
    }

    private IntoElement renderHeading(Map<String, Object> node) {
      stats.headings++;
      var attrs = attrs(node);
      var level = intValue(attrs.get("level"), 2);
      if (level < 1) {
        level = 1;
      }
      if (level > 6) {
        level = 6;
      }
      var originalLevel = level;
      if (lastHeadingLevel > 0 && level > lastHeadingLevel + 1) {
        level = lastHeadingLevel + 1;
      }
      if (level != originalLevel) {
        stats.headingLevelAdjustments++;
        stats.notes.add(
            pageId + ": ADF heading h" + originalLevel + " rendered as h" + level
                + " because Tessera rejects heading-level-skip");
      }
      lastHeadingLevel = level;
      var label = plainText(node).strip();
      if (label.isEmpty()) {
        label = "Seção";
      }
      var headingId = headingId(node);
      var heading =
          switch (level) {
            case 1 -> h1();
            case 2 -> h2();
            case 3 -> h3();
            case 4 -> h4();
            case 5 -> h5();
            default -> h6();
          };
      heading.children(inlineNodes(content(node)));
      applyAlignment(heading, node);
      if (headingId != null && usedIds.add(headingId)) {
        heading.id(ElementRef.page(headingId));
      }
      return heading;
    }

    private IntoElement renderList(Map<String, Object> node, boolean ordered) {
      stats.lists++;
      var list = ordered ? ol() : ul();
      if (ordered) {
        var order = attrs(node).get("order");
        if (order instanceof Number number && number.intValue() > 0) {
          list.attr("start", Integer.toString(number.intValue()));
        }
      }
      for (var item : content(node)) {
        list.child(renderListItem(Json.object(item)));
      }
      return list;
    }

    private IntoElement renderListItem(Map<String, Object> node) {
      stats.node(Json.string(node.get("type")));
      var item = li();
      for (var child : content(node)) {
        item.child(renderBlock(Json.object(child)));
      }
      return item;
    }

    private IntoElement renderTable(Map<String, Object> node) {
      stats.tables++;
      var tableEl = table();
      var rows = content(node);
      var headRows = new ArrayList<Map<String, Object>>();
      var bodyRows = new ArrayList<Map<String, Object>>();
      var inHead = true;
      for (var raw : rows) {
        var row = Json.object(raw);
        if (inHead && rowIsHeader(row)) {
          headRows.add(row);
        } else {
          inHead = false;
          bodyRows.add(row);
        }
      }
      if (!headRows.isEmpty()) {
        var head = thead();
        for (var row : headRows) {
          head.child(renderRow(row));
        }
        tableEl.child(head);
      }
      var body = tbody();
      for (var row : bodyRows) {
        body.child(renderRow(row));
      }
      if (!bodyRows.isEmpty() || headRows.isEmpty()) {
        tableEl.child(body);
      }
      return div().overflowX(Overflow.AUTO).child(tableEl);
    }

    private boolean rowIsHeader(Map<String, Object> row) {
      var cells = content(row);
      if (cells.isEmpty()) {
        return false;
      }
      for (var cell : cells) {
        if (!"tableHeader".equals(Json.string(Json.object(cell).get("type")))) {
          return false;
        }
      }
      return true;
    }

    private IntoElement renderRow(Map<String, Object> node) {
      stats.node("tableRow");
      var row = tr();
      for (var cell : content(node)) {
        row.child(renderCell(Json.object(cell)));
      }
      return row;
    }

    private IntoElement renderCell(Map<String, Object> node) {
      var type = Json.string(node.get("type"));
      stats.node(type);
      var header = "tableHeader".equals(type);
      var cell = header ? th() : td();
      if (header) {
        cell.attr("scope", "col");
      }
      var attrs = attrs(node);
      var colspan = intValue(attrs.get("colspan"), 1);
      var rowspan = intValue(attrs.get("rowspan"), 1);
      if (colspan > 1) {
        cell.attr("colspan", Integer.toString(colspan));
      }
      if (rowspan > 1) {
        cell.attr("rowspan", Integer.toString(rowspan));
      }
      var background = Json.string(attrs.get("background"));
      if (background != null) {
        CssColor.parseHex(background).ifPresent(cell::bg);
      }
      for (var child : content(node)) {
        cell.child(renderBlock(Json.object(child)));
      }
      return cell;
    }

    private IntoElement renderPanel(Map<String, Object> node) {
      stats.panels++;
      var panelType = Json.string(attrs(node).get("panelType"));
      var kind =
          switch (panelType == null ? "info" : panelType) {
            case "warning", "note" -> Callout.Kind.WARNING;
            case "error" -> Callout.Kind.CAUTION;
            case "success" -> Callout.Kind.TIP;
            default -> Callout.Kind.NOTE;
          };
      var callout = Callout.of(kind);
      callout.title(panelType == null ? "Painel" : panelType);
      for (var child : content(node)) {
        callout.child(renderBlock(Json.object(child)));
      }
      return callout;
    }

    private IntoElement renderQuote(Map<String, Object> node) {
      var quote = dev.nthings.tessera.core.Elements.blockquote();
      for (var child : content(node)) {
        quote.child(renderBlock(Json.object(child)));
      }
      return quote;
    }

    private IntoElement renderMediaBlock(Map<String, Object> node) {
      var figure = div();
      for (var child : content(node)) {
        figure.child(renderInline(Json.object(child)));
      }
      return figure;
    }

    private IntoElement renderCodeBlock(Map<String, Object> node) {
      var text = plainText(node);
      return dev.nthings.tessera.components.CodeBlock.of(text);
    }

    private IntoElement renderMacro(Map<String, Object> node) {
      stats.macros++;
      var attrs = attrs(node);
      var key = Json.string(attrs.get("extensionKey"));
      if ("toc".equals(key)) {
        stats.notes.add(pageId + ": toc macro rendered as a heading list collected from the same ADF");
        return portableToc();
      }
      if ("children".equals(key)) {
        var kids = children.getOrDefault(pageId, List.of());
        var list = ul();
        if (kids.isEmpty()) {
          list.child(li("Nenhuma página filha nesta árvore."));
        } else {
          for (var kid : kids) {
            list.child(li(a(routeFor(kid), titles.getOrDefault(kid, kid))));
          }
        }
        stats.notes.add(pageId + ": children macro expanded from tree metadata, not from ADF body");
        return div().child(p("Páginas filho")).child(list);
      }
      stats.unknown("macro:" + key);
      return fallback(node, "macro:" + key);
    }

    private void addInline(TagElement parent, List<Object> nodes) {
      for (var child : nodes) {
        parent.child(renderInline(Json.object(child)));
      }
    }

    private List<IntoElement> inlineNodes(List<Object> nodes) {
      var out = new ArrayList<IntoElement>();
      for (var child : nodes) {
        out.add(renderInline(Json.object(child)));
      }
      return out;
    }

    private IntoElement renderInline(Map<String, Object> node) {
      var type = Json.string(node.get("type"));
      stats.node(type);
      return switch (type) {
        case "text" -> renderText(node);
        case "hardBreak" -> br();
        case "inlineCard", "blockCard", "embedCard" -> renderCard(node);
        case "mediaInline", "media" -> renderMedia(node);
        case "mention", "emoji", "date", "status", "inlineExtension" -> {
          stats.unknown(type);
          yield fallback(node, type);
        }
        default -> {
          if (isBlock(type)) {
            yield renderBlock(node);
          }
          stats.unknown(type);
          yield fallback(node, type);
        }
      };
    }

    private IntoElement renderText(Map<String, Object> node) {
      IntoElement current = span(Json.string(node.get("text")) == null ? "" : Json.string(node.get("text")));
      var marks = node.get("marks");
      if (!(marks instanceof List<?> list)) {
        return current;
      }
      for (var raw : list) {
        var mark = Json.object(raw);
        var type = Json.string(mark.get("type"));
        stats.node("mark:" + type);
        current =
            switch (type) {
              case "strong" -> strong(current);
              case "em" -> em(current);
              case "code" -> code(current);
              case "underline" -> u(current);
              case "strike" -> dev.nthings.tessera.core.Elements.s(current);
              case "link" -> renderLinkMark(mark, current);
              case "textColor" -> colorSpan(mark, current);
              case "alignment", "breakout" -> current;
              case "subsup" -> subsup(mark, current);
              default -> {
                stats.unknown("mark:" + type);
                yield current;
              }
            };
      }
      return current;
    }

    private IntoElement renderLinkMark(Map<String, Object> mark, IntoElement content) {
      stats.links++;
      var href = Json.string(attrs(mark).get("href"));
      return a(rewriteHref(href)).child(content);
    }

    private IntoElement colorSpan(Map<String, Object> mark, IntoElement content) {
      var color = Json.string(attrs(mark).get("color"));
      var painted = span().child(content);
      if (color != null) {
        CssColor.parseHex(color).ifPresent(painted::textColor);
      }
      return painted;
    }

    private IntoElement subsup(Map<String, Object> mark, IntoElement content) {
      var kind = Json.string(attrs(mark).get("type"));
      return "sub".equals(kind)
          ? dev.nthings.tessera.core.Elements.sub().child(content)
          : dev.nthings.tessera.core.Elements.sup().child(content);
    }

    private IntoElement renderCard(Map<String, Object> node) {
      stats.links++;
      var url = Json.string(attrs(node).get("url"));
      var href = rewriteHref(url);
      var label = cardLabel(url);
      return a(href, label);
    }

    private IntoElement renderMedia(Map<String, Object> node) {
      stats.images++;
      var attrs = attrs(node);
      var id = Json.string(attrs.get("id"));
      var alt = Json.string(attrs.get("alt"));
      if (alt == null || alt.isBlank()) {
        alt = "imagem";
      }
      var media = id == null ? null : mediaIndex.get(id);
      if (media == null || !publishedMedia.contains(id)) {
        stats.missingMedia++;
        return span("[mídia ausente: " + alt + "]");
      }
      var record = Json.object(media);
      var local = Json.string(record.get("localPath"));
      var fileName = Path.of(local).getFileName().toString();
      var image = img("/media/" + fileName, alt);
      var width = intValue(attrs.get("width"), 0);
      var height = intValue(attrs.get("height"), 0);
      if (width > 0 && height > 0) {
        image.dimensions(width, height);
      } else {
        image.unknownDimensions();
      }
      if ("mediaInline".equals(Json.string(node.get("type")))) {
        // ADF stores intrinsic pixels; Confluence scales inline icons in the editor chrome.
        image.maxBlockSize(CssLength.rem(1.5)).maxInlineSize(CssLength.rem(1.5));
      }
      return image;
    }

    private IntoElement fallback(Map<String, Object> node, String type) {
      var text = plainText(node).strip();
      var box = Callout.of(Callout.Kind.NOTE);
      box.title("ADF " + type);
      box.child(p(text.isEmpty() ? "Nó ADF sem texto visível." : text));
      return box;
    }

    private void applyAlignment(TagElement element, Map<String, Object> node) {
      var align = findAlignment(node);
      if (align == null) {
        return;
      }
      switch (align) {
        case "center" -> element.textAlign(TextAlign.CENTER);
        case "end", "right" -> element.textAlign(TextAlign.RIGHT);
        case "start", "left" -> element.textAlign(TextAlign.LEFT);
        default -> {}
      }
    }

    private String findAlignment(Map<String, Object> node) {
      var marks = node.get("marks");
      if (marks instanceof List<?> list) {
        for (var raw : list) {
          var mark = Json.object(raw);
          if ("alignment".equals(Json.string(mark.get("type")))) {
            return Json.string(attrs(mark).get("align"));
          }
        }
      }
      for (var child : content(node)) {
        var found = findAlignment(Json.object(child));
        if (found != null) {
          return found;
        }
      }
      return null;
    }

    private String rewriteHref(String href) {
      if (href == null || href.isBlank()) {
        return "#";
      }
      var matcher = PAGE_ID.matcher(href);
      if (matcher.find()) {
        var id = matcher.group(1);
        if (pages.containsKey(id)) {
          stats.rewrittenLinks++;
          var fragment = "";
          var hash = href.indexOf('#');
          if (hash >= 0) {
            fragment = href.substring(hash);
          }
          return routeFor(id) + fragment;
        }
      }
      stats.externalLinks++;
      return href;
    }

    private String cardLabel(String url) {
      if (url == null) {
        return "link";
      }
      var matcher = PAGE_ID.matcher(url);
      if (matcher.find()) {
        var id = matcher.group(1);
        if (titles.containsKey(id)) {
          return titles.get(id);
        }
      }
      return url;
    }

    private String routeFor(String id) {
      var root = pages.values().stream()
          .filter(page -> page.get("parentId") == null)
          .map(page -> Json.string(page.get("id")))
          .findFirst()
          .orElse(id);
      return id.equals(root) ? "/" : "/pages/" + id + "/";
    }

    private static boolean isBlock(String type) {
      return switch (type) {
        case "paragraph",
            "heading",
            "bulletList",
            "orderedList",
            "table",
            "panel",
            "blockquote",
            "rule",
            "mediaSingle",
            "mediaGroup",
            "extension",
            "codeBlock" ->
            true;
        default -> false;
      };
    }
  }

  private static List<Object> content(Map<String, Object> node) {
    var content = node.get("content");
    return content instanceof List<?> ? Json.array(content) : List.of();
  }

  private static Map<String, Object> attrs(Map<String, Object> node) {
    var attrs = node.get("attrs");
    return attrs instanceof Map<?, ?> ? Json.object(attrs) : Map.of();
  }

  private static int intValue(Object value, int fallback) {
    if (value instanceof Number number) {
      return (int) Math.round(number.doubleValue());
    }
    if (value instanceof String text) {
      try {
        return (int) Math.round(Double.parseDouble(text));
      } catch (NumberFormatException ignored) {
        return fallback;
      }
    }
    return fallback;
  }

  private static String plainText(Map<String, Object> node) {
    if ("text".equals(Json.string(node.get("type")))) {
      var text = Json.string(node.get("text"));
      return text == null ? "" : text;
    }
    var builder = new StringBuilder();
    for (var child : content(node)) {
      builder.append(plainText(Json.object(child)));
    }
    return builder.toString();
  }
}
