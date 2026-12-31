package dev.nthings.tessera.markdown;

import static dev.nthings.tessera.core.Elements.a;
import static dev.nthings.tessera.core.Elements.blockquote;
import static dev.nthings.tessera.core.Elements.br;
import static dev.nthings.tessera.core.Elements.code;
import static dev.nthings.tessera.core.Elements.del;
import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.core.Elements.em;
import static dev.nthings.tessera.core.Elements.fragment;
import static dev.nthings.tessera.core.Elements.hr;
import static dev.nthings.tessera.core.Elements.input;
import static dev.nthings.tessera.core.Elements.li;
import static dev.nthings.tessera.core.Elements.ol;
import static dev.nthings.tessera.core.Elements.p;
import static dev.nthings.tessera.core.Elements.strong;
import static dev.nthings.tessera.core.Elements.tbody;
import static dev.nthings.tessera.core.Elements.td;
import static dev.nthings.tessera.core.Elements.text;
import static dev.nthings.tessera.core.Elements.th;
import static dev.nthings.tessera.core.Elements.thead;
import static dev.nthings.tessera.core.Elements.tr;
import static dev.nthings.tessera.core.Elements.ul;

import dev.nthings.tessera.components.Callout;
import dev.nthings.tessera.components.Heading;
import dev.nthings.tessera.components.Image;
import dev.nthings.tessera.core.Component;
import dev.nthings.tessera.core.DocumentContent;
import dev.nthings.tessera.core.Element;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.InputType;
import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.core.Placer;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.css.Overflow;
import dev.nthings.tessera.css.TextAlign;
import dev.nthings.tessera.diagnostic.SourceLocation;
import dev.nthings.tessera.document.DocumentComponent;
import dev.nthings.tessera.document.Documents;
import dev.nthings.tessera.document.components.Footnote;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;
import org.commonmark.ext.footnotes.FootnoteDefinition;
import org.commonmark.ext.footnotes.FootnoteReference;
import org.commonmark.ext.footnotes.InlineFootnote;
import org.commonmark.ext.gfm.alerts.Alert;
import org.commonmark.ext.gfm.alerts.AlertTitle;
import org.commonmark.ext.gfm.strikethrough.Strikethrough;
import org.commonmark.ext.gfm.tables.TableBlock;
import org.commonmark.ext.gfm.tables.TableBody;
import org.commonmark.ext.gfm.tables.TableCell;
import org.commonmark.ext.gfm.tables.TableHead;
import org.commonmark.ext.gfm.tables.TableRow;
import org.commonmark.ext.heading.anchor.IdGenerator;
import org.commonmark.ext.image.attributes.ImageAttributes;
import org.commonmark.ext.task.list.items.TaskListItemMarker;
import org.commonmark.node.AbstractVisitor;
import org.commonmark.node.BlockQuote;
import org.commonmark.node.BulletList;
import org.commonmark.node.Code;
import org.commonmark.node.CustomBlock;
import org.commonmark.node.DefinitionMap;
import org.commonmark.node.Document;
import org.commonmark.node.Emphasis;
import org.commonmark.node.FencedCodeBlock;
import org.commonmark.node.HardLineBreak;
import org.commonmark.node.HtmlBlock;
import org.commonmark.node.HtmlInline;
import org.commonmark.node.IndentedCodeBlock;
import org.commonmark.node.ListBlock;
import org.commonmark.node.ListItem;
import org.commonmark.node.Node;
import org.commonmark.node.OrderedList;
import org.commonmark.node.Paragraph;
import org.commonmark.node.SoftLineBreak;
import org.commonmark.node.StrongEmphasis;
import org.commonmark.node.Text;
import org.commonmark.node.ThematicBreak;

/// Converts one parsed Markdown document to a portable layout. Raw HTML, footnote references and
/// fence renderers' output are document content, placed in it with [Documents#compose].
final class MarkdownConverter {

  private static final Pattern PIXELS = Pattern.compile("[1-9]\\d{0,8}");

  private final Markdown.Settings options;
  private final String name;
  private final IdGenerator headingIds = IdGenerator.builder().defaultId("section").build();
  private final Set<String> usedHeadingIds = new HashSet<>();
  private final DefinitionMap<Footnote> footnotes = new DefinitionMap<>(Footnote.class);

  MarkdownConverter(Markdown.Settings options, String name) {
    this.options = options;
    this.name = name;
  }

  DocumentContent body(Document document) {
    var content = content(document);
    document.accept(
        new AbstractVisitor() {
          @Override
          public void visit(CustomBlock block) {
            if (block instanceof FootnoteDefinition definition
                && footnotes.get(definition.getLabel()) == null) {
              footnotes.putIfAbsent(definition.getLabel(), Footnote.of(content(definition)));
            }
            visitChildren(block);
          }
        });
    return content;
  }

  private DocumentContent content(Node parent) {
    return Documents.compose(at -> fragment().children(children(parent, at)));
  }

  private List<Element> children(Node parent, Placer<DocumentContent> at) {
    var children = new ArrayList<Element>();
    for (var node = parent.getFirstChild(); node != null; node = node.getNext()) {
      var child = node;
      var spans = node.getSourceSpans();
      if (spans.isEmpty()) {
        children.add(convert(child, at).intoElement());
      } else {
        var origin =
            new SourceLocation(
                name,
                spans.getFirst().getLineIndex() + 1,
                spans.getFirst().getColumnIndex() + 1,
                null,
                options.origin);
        children.add(Elements.at(origin, () -> convert(child, at)));
      }
    }
    return children;
  }

  private IntoElement convert(Node node, Placer<DocumentContent> at) {
    return switch (node) {
      case org.commonmark.node.Heading heading -> heading(heading, at);
      case Paragraph paragraph -> paragraph(paragraph, at);
      case BlockQuote quote -> blockquote().children(children(quote, at));
      case BulletList list -> ul().children(children(list, at));
      case OrderedList list -> orderedList(list).children(children(list, at));
      case ListItem item -> li().children(children(item, at));
      case FencedCodeBlock fenced -> at.place(fence(fenced));
      case IndentedCodeBlock indented ->
          at.place(
              options.code.apply(
                  new Fence("", "", trimEnd(indented.getLiteral()), line(indented))));
      case ThematicBreak _ -> hr();
      case HtmlBlock html -> at.place(Documents.rawHtml(html.getLiteral()));
      // A table wider than its column scrolls on its own instead of widening the page.
      case TableBlock table ->
          div(Elements.table().children(children(table, at))).tabIndex(0).overflowX(Overflow.AUTO);
      case TableHead head -> thead().children(children(head, at));
      case TableBody rows -> tbody().children(children(rows, at));
      case TableRow row -> tr().children(children(row, at));
      case TableCell cell -> cell(cell).children(children(cell, at));
      case Alert alert -> alert(alert, at);
      case Text text -> text(smart(text));
      case SoftLineBreak _ -> text("\n");
      case HardLineBreak _ -> br();
      case Code code -> code(code.getLiteral());
      case Emphasis emphasis -> em().children(children(emphasis, at));
      case StrongEmphasis strong -> strong().children(children(strong, at));
      case Strikethrough strikethrough -> del().children(children(strikethrough, at));
      case org.commonmark.node.Link link -> link(link).children(children(link, at));
      case org.commonmark.node.Image image -> image(image);
      case HtmlInline html -> at.place(Documents.rawHtml(html.getLiteral()));
      case FootnoteReference reference -> at.place(footnote(reference.getLabel()));
      case InlineFootnote note -> at.place(Footnote.of(content(note)).reference());
      // Front matter, link and footnote definitions, task markers, and an alert's title are read
      // elsewhere.
      default -> Elements.empty();
    };
  }

  /// A reference to the note `label`. Notes may refer to each other, so the note is looked up when
  /// the page compiles, once all of them exist.
  private DocumentComponent footnote(String label) {
    var notes = footnotes;
    return _ -> Objects.requireNonNull(notes.get(label)).reference();
  }

  /// The checkbox of a task list item starts the item's first line, inside its paragraph.
  private IntoElement paragraph(Paragraph paragraph, Placer<DocumentContent> at) {
    var host = isBare(paragraph) ? fragment() : p();
    if (paragraph.getPrevious() instanceof TaskListItemMarker marker) {
      host.children(taskMarker(marker), text(" "));
    }
    return host.children(children(paragraph, at));
  }

  /// The paragraphs of tight list items and of one-paragraph footnotes have no `<p>`.
  private static boolean isBare(Paragraph paragraph) {
    var parent = paragraph.getParent();
    return parent instanceof FootnoteDefinition
        ? paragraph.getPrevious() == null && paragraph.getNext() == null
        : parent instanceof ListItem && ((ListBlock) parent.getParent()).isTight();
  }

  private IntoElement heading(org.commonmark.node.Heading heading, Placer<DocumentContent> at) {
    var ref = ElementRef.page(headingId(plainText(heading, Text::getLiteral)));
    return Heading.of(heading.getLevel(), plainText(heading, this::smart), new IntoElement[0])
        .children(children(heading, at))
        .id(ref)
        .outline(ref)
        .onlyIf(options.permalinks && heading.getLevel() > 1, Heading::permalink);
  }

  /// The generator numbers repeats of one title, so `A`, `A`, `A-1` gives `a-1` twice.
  private String headingId(String title) {
    while (true) {
      var id = headingIds.generateId(title);
      if (usedHeadingIds.add(id)) {
        return id;
      }
    }
  }

  private static TagElement orderedList(OrderedList list) {
    var start = list.getMarkerStartNumber();
    return start != null && start != 1 ? ol().attr("start", start.toString()) : ol();
  }

  private DocumentContent fence(FencedCodeBlock fenced) {
    var info = fenced.getInfo() == null ? "" : fenced.getInfo().strip();
    var language = info.split("\\s+", 2)[0];
    var fence = new Fence(language, info, trimEnd(fenced.getLiteral()), line(fenced) + 1);
    return options
        .fences
        .getOrDefault(language.toLowerCase(Locale.ROOT), options.code)
        .apply(fence);
  }

  /// The line on which `node` starts, counted from 1.
  private static int line(Node node) {
    return node.getSourceSpans().getFirst().getLineIndex() + 1;
  }

  private static TagElement cell(TableCell cell) {
    // An empty corner in a comparison table has no heading to announce.
    var host = cell.isHeader() && cell.getFirstChild() != null ? th().attr("scope", "col") : td();
    return switch (cell.getAlignment()) {
      case null -> host;
      case LEFT -> host.textAlign(TextAlign.START);
      case CENTER -> host.textAlign(TextAlign.CENTER);
      case RIGHT -> host.textAlign(TextAlign.END);
    };
  }

  private IntoElement alert(Alert alert, Placer<DocumentContent> at) {
    var callout = Callout.of(Callout.Kind.valueOf(alert.getType())).children(children(alert, at));
    if (alert.getFirstChild() instanceof AlertTitle title) {
      callout.title(plainText(title, this::smart));
    }
    return callout;
  }

  private TagElement link(org.commonmark.node.Link link) {
    return a(options.urlResolver.apply(link.getDestination()))
        .ifPresent(link.getTitle(), TagElement::title);
  }

  private IntoElement image(org.commonmark.node.Image node) {
    var source = options.urlResolver.apply(node.getDestination());
    if (source.isBlank()) {
      return imageProblem(
          "Image has no source", "Write its path or URL, as in `![Logo](/logo.svg)`.");
    }
    var size = new HashMap<String, String>();
    // The extension appends the attributes to the image they follow, with names in any case.
    if (node.getLastChild() instanceof ImageAttributes last) {
      last.getAttributes().forEach((name, value) -> size.put(name.toLowerCase(Locale.ROOT), value));
    }
    for (var value : size.values()) {
      if (!PIXELS.matcher(value).matches()) {
        return imageProblem(
            "Image size `" + value + "` is not a whole number of pixels",
            "Write the size as in `{width=640 height=480}`, or leave it out.");
      }
    }
    var image =
        Image.of(source, plainText(node, this::smart))
            .element(img -> img.ifPresent(node.getTitle(), TagElement::title));
    var width = size.get("width");
    var height = size.get("height");
    if (width != null && height != null) {
      return image.dimensions(Integer.parseInt(width), Integer.parseInt(height));
    }
    return image.unknownDimensions().element(img -> size.forEach(img::attr));
  }

  /// Reports the problem with the page's other errors, at the image's position.
  private static Component imageProblem(String message, String fix) {
    return context -> {
      context.report("markdown-image", message, fix);
      return Elements.empty();
    };
  }

  private static TagElement taskMarker(TaskListItemMarker marker) {
    return input(InputType.CHECKBOX)
        .boolAttr("disabled")
        .initialChecked(marker.isChecked())
        .ariaLabel(marker.isChecked() ? "Done" : "Not done");
  }

  private String smart(Text text) {
    return options.smartPunctuation ? SmartPunctuation.apply(text) : text.getLiteral();
  }

  /// The text of `node` without markup or inline notes, reading each text run with `run`.
  private static String plainText(Node node, Function<Text, String> run) {
    var text = new StringBuilder();
    appendText(node, run, text);
    return text.toString().strip();
  }

  private static void appendText(Node node, Function<Text, String> run, StringBuilder text) {
    for (var child = node.getFirstChild(); child != null; child = child.getNext()) {
      switch (child) {
        case Text literal -> text.append(run.apply(literal));
        case Code code -> text.append(code.getLiteral());
        case SoftLineBreak _, HardLineBreak _ -> text.append(' ');
        case InlineFootnote _ -> {}
        default -> appendText(child, run, text);
      }
    }
  }

  private static String trimEnd(String code) {
    return code.endsWith("\n") ? code.substring(0, code.length() - 1) : code;
  }
}
