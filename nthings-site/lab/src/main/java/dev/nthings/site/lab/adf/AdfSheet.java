package dev.nthings.site.lab.adf;

import static dev.nthings.tessera.core.Elements.*;

import dev.nthings.adf4j.ast.*;
import dev.nthings.site.design.Look;
import dev.nthings.tessera.browser.LiveElement;
import dev.nthings.tessera.browser.SharedView.Controls;
import dev.nthings.tessera.browser.event.Events;
import dev.nthings.tessera.components.Callout;
import dev.nthings.tessera.components.Icon;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.HtmlTag;
import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.core.Role;
import dev.nthings.tessera.core.Scope;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.core.ViewContext;
import dev.nthings.tessera.css.*;
import dev.nthings.tessera.css.Border;
import dev.nthings.tessera.css.TextAlign;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;

/// An ADF document as Tessera elements, with no HTML in between: a sealed node type becomes an
/// element, so there is nothing to sanitize. Every block can be pressed to select its node.
final class AdfSheet {
  static final ElementRef SELECTED = ElementRef.page("bench-selected");

  /// Names the selected block, and the panel that shows its forms, for the wire between them.
  static final Anchor PICKED = Anchor.named("adf-picked");

  static final Anchor FORMS = Anchor.named("adf-forms");

  private final String selected;
  private final Controls wiring;
  private final Consumer<String> select;

  AdfSheet(String selected, Controls wiring, Consumer<String> select) {
    this.selected = selected;
    this.wiring = wiring;
    this.select = select;
  }

  /// The sheet that shows `document`.
  Scope sheet(AdfDocument document) {
    return new Sheet(article().children(blocks(document.content(), "")));
  }

  private List<IntoElement> blocks(List<? extends AdfNode> nodes, String parent) {
    var elements = new ArrayList<IntoElement>(nodes.size());
    for (var i = 0; i < nodes.size(); i++) {
      elements.add(block(nodes.get(i), parent + "/content/" + i));
    }
    return elements;
  }

  /// `tag` as the element of the node at `pointer`.
  private IntoElement node(AdfNode node, String pointer, TagElement tag) {
    tag.attr("data-node", node.type());
    if (pointer.equals(selected)) {
      tag.id(SELECTED).attr("data-selected", "");
    }
    return wiring.bind(
        () -> tag,
        root ->
            LiveElement.of(tag)
                .on(
                    Events.CLICK,
                    event -> {
                      event.stopPropagation();
                      root.update(() -> select.accept(pointer)).run();
                    }));
  }

  private IntoElement block(AdfNode node, String at) {
    var content = node.content();
    return switch (node) {
      case Paragraph _ -> node(node, at, p().children(inlines(content)));
      case Heading heading ->
          node(
              node,
              at,
              el(HtmlTag.heading(Math.clamp(heading.level() + 1, 2, 6)))
                  .children(inlines(content)));
      case Blockquote _ -> node(node, at, blockquote().children(blocks(content, at)));
      case CodeBlock code ->
          node(node, at, div().child(pre().tabIndex(0).child(code().text(code.text()))));
      case Panel panel ->
          node(node, at, div(Callout.of(kind(panel.panelType())).children(blocks(content, at))));
      case Rule _ -> node(node, at, hr());
      case BulletList _ -> node(node, at, ul().children(blocks(content, at)));
      case OrderedList list ->
          node(
              node,
              at,
              ol().attr("start", Integer.toString(list.order())).children(blocks(content, at)));
      case ListItem _ -> node(node, at, li().children(blocks(content, at)));
      case TaskList _, DecisionList _ ->
          node(node, at, ul().attr("class", "marks").children(blocks(content, at)));
      case TaskItem item -> mark(node, at, item.state() == TaskState.DONE, inlines(content));
      case BlockTaskItem item ->
          mark(node, at, item.state() == TaskState.DONE, blocks(content, at));
      case DecisionItem _ -> mark(node, at, true, inlines(content));
      case Table _ ->
          node(
              node,
              at,
              div()
                  .attr("class", "table")
                  .tabIndex(0)
                  .child(table().child(tbody().children(blocks(content, at)))));
      case TableRow _ -> node(node, at, tr().children(blocks(content, at)));
      case TableCell cell -> {
        var tag = cell.header() ? th().attr("scope", "col") : td();
        if (cell.colspan() > 1) {
          tag.attr("colspan", Integer.toString(cell.colspan()));
        }
        if (cell.rowspan() > 1) {
          tag.attr("rowspan", Integer.toString(cell.rowspan()));
        }
        yield node(node, at, tag.children(blocks(content, at)));
      }
      case Expand expand -> expand(node, at, expand.title(), content);
      case NestedExpand expand -> expand(node, at, expand.title(), content);
      case LayoutSection _ ->
          node(node, at, div().attr("class", "columns").children(blocks(content, at)));
      case AdfMedia media -> node(node, at, div().attr("class", "stand-in").text(label(media)));
      case AdfCard card -> node(node, at, p().child(card(card)));
      case AdfExtension extension ->
          node(
              node,
              at,
              div()
                  .attr("class", "stand-in")
                  .text(String.valueOf(extension.extensionKey()))
                  .children(blocks(content, at)));
      case AdfUnknown _ ->
          node(node, at, div().attr("class", "stand-in").text("Unknown node " + node.type()));
      case AdfInline inline -> node(node, at, p().child(inline(inline)));
      default -> node(node, at, div().children(blocks(content, at)));
    };
  }

  private IntoElement expand(
      AdfNode node, String at, String title, List<? extends AdfNode> content) {
    return node(
        node,
        at,
        div(
            details(summary(title.isBlank() ? "Details" : title))
                .boolAttr("open")
                .children(blocks(content, at))));
  }

  private IntoElement mark(
      AdfNode node, String at, boolean done, List<? extends IntoElement> content) {
    return node(
        node,
        at,
        li().child(
                span()
                    .attr("class", done ? "box done" : "box")
                    .role(Role.IMG)
                    .ariaLabel(done ? "Done" : "To do")
                    .child(done ? Icon.stroked(14, Icon.polyline("20 6 9 17 4 12")) : fragment()))
            .child(div().children(content)));
  }

  private static Callout.Kind kind(@Nullable PanelType type) {
    return switch (type) {
      case WARNING -> Callout.Kind.WARNING;
      case ERROR -> Callout.Kind.CAUTION;
      case TIP, SUCCESS -> Callout.Kind.TIP;
      case NOTE -> Callout.Kind.IMPORTANT;
      case INFO, CUSTOM -> Callout.Kind.NOTE;
      case null -> Callout.Kind.NOTE;
    };
  }

  private static String label(AdfMedia media) {
    var name = media.alt() != null ? media.alt() : media.fileName();
    return "Media: " + (name != null ? name : media.url() != null ? media.url() : media.id());
  }

  private static List<IntoElement> inlines(List<? extends AdfNode> nodes) {
    return nodes.stream().map(node -> inline((AdfInline) node)).toList();
  }

  private static IntoElement inline(AdfInline node) {
    return switch (node) {
      case Text text -> marked(text(text.text()), text.marks());
      case HardBreak _ -> br();
      case Mention mention -> span().attr("class", "chip").text(mention.text());
      case Emoji emoji ->
          text(emoji.text() != null ? emoji.text() : String.valueOf(emoji.shortName()));
      case Date date -> span().attr("class", "chip").text(day(date));
      case Status status ->
          span()
              .attr(
                  "class",
                  "status " + (status.color() == null ? "neutral" : status.color().value()))
              .text(String.valueOf(status.text()));
      case Placeholder placeholder -> em(placeholder.text());
      case AdfCard card -> card(card);
      case MediaInline media -> span().attr("class", "chip").text(label(media));
      case InlineExtension extension ->
          span().attr("class", "chip").text(String.valueOf(extension.extensionKey()));
      default -> span().attr("class", "chip").text(node.type());
    };
  }

  private static String day(Date date) {
    try {
      return Look.DAY.format(
          Instant.ofEpochMilli(Long.parseLong(String.valueOf(date.timestamp())))
              .atZone(ZoneOffset.UTC));
    } catch (RuntimeException _) {
      return "No date";
    }
  }

  private static IntoElement card(AdfCard card) {
    var url = card.url();
    return url != null && isWeb(url)
        ? a(url, card.title() != null ? card.title() : url).attr("rel", "noreferrer")
        : span().attr("class", "chip").text(String.valueOf(card.title()));
  }

  /// Whether a link from a document may be followed: other schemes stay plain text.
  private static boolean isWeb(String url) {
    return url.startsWith("https://") || url.startsWith("http://");
  }

  private static IntoElement marked(IntoElement content, List<AdfMark> marks) {
    var element = content;
    for (var mark : marks) {
      element =
          switch (mark) {
            case Strong _ -> strong(element);
            case Em _ -> em(element);
            case Code _ -> code(element);
            case Strike _ -> s(element);
            case Underline _ -> u(element);
            case SubSup level -> "sup".equals(level.subSupType()) ? sup(element) : sub(element);
            case Link link when link.href() != null && isWeb(link.href()) ->
                a(link.href(), element).attr("rel", "noreferrer");
            default -> element;
          };
    }
    return element;
  }

  /// The styles of a sheet. The content is built before the scope expands, because the browser
  /// places live elements in it.
  private record Sheet(TagElement content) implements Scope {
    private static final Border LINE = Border.hairline(Tokens.BORDER_SUBTLE);

    @Override
    public String scopeName() {
      return "adf-sheet";
    }

    @Override
    public String scopeId() {
      return "sheet";
    }

    @Override
    public void configureScope(ScopeStyle scope) {
      scope
          .root(s -> s.flex().flexCol().gap(Tokens.SPACE_4).lineHeight(1.65))
          .select(":scope [data-node]", s -> s.relative())
          .select(":scope [data-node]:is(.live *)", s -> s.cursor(Cursor.POINTER))
          .select(
              ":scope [data-node]:is(.live *):hover:not(:has([data-node]:hover))",
              s ->
                  s.outline(Border.solid(CssLength.px(1), Look.TRACE))
                      .outlineOffset(CssLength.px(4)))
          .select(
              ":scope [data-selected]",
              s ->
                  s.anchorName(PICKED)
                      .bg(Look.SIGNAL.mixTransparent(22))
                      .outline(Border.solid(CssLength.px(2), Look.SIGNAL_LINE))
                      .outlineOffset(CssLength.px(4)))
          // A table scrolls, which would cut an outline outside its cells.
          .select(":scope :is(tr, td, th)[data-node]", s -> s.outlineOffset(CssLength.px(-2)))
          .select(":scope [data-node] > [data-scope]", s -> s.my(CssLength.zero()))
          .select(":scope h2", s -> s.fontSize(Tokens.FONT_SIZE_2XL))
          .select(":scope h3", s -> s.fontSize(Tokens.FONT_SIZE_XL).mt(Tokens.SPACE_3))
          .select(":scope :is(ul, ol):not(.marks)", s -> s.ps(Tokens.SPACE_6))
          .select(":scope .marks", s -> s.listStyleNone().flex().flexCol().gap(Tokens.SPACE_2))
          .select(":scope .marks > li", s -> s.flex().gap(Tokens.SPACE_2_5).itemsStart())
          .select(
              ":scope .box",
              s ->
                  s.inlineFlex()
                      .itemsCenter()
                      .justifyCenter()
                      .flexShrink(0)
                      .inlineSize(CssLength.rem(1.125))
                      .blockSize(CssLength.rem(1.125))
                      .mt(CssLength.rem(0.25))
                      .border(Border.solid(CssLength.px(1), Tokens.TEXT_MUTED))
                      .rounded(Tokens.RADIUS_SM))
          .select(
              ":scope .box.done",
              s ->
                  s.bg(Tokens.ACCENT_PRIMARY)
                      .borderColor(Tokens.ACCENT_PRIMARY)
                      .textColor(Tokens.SURFACE_CANVAS))
          .select(":scope .table", s -> s.overflowX(Overflow.AUTO))
          .select(
              ":scope table",
              s -> s.inlineSize(CssLength.pct(100)).tabularNums().borderSeparateZero())
          .select(
              ":scope :is(td, th)",
              s ->
                  s.textAlign(TextAlign.START)
                      .px(Tokens.SPACE_3)
                      .py(Tokens.SPACE_2)
                      .borderBlockEnd(LINE))
          .select(":scope th", s -> s.fontWeight(600).textColor(Tokens.TEXT_MUTED))
          .select(
              ":scope pre",
              s ->
                  s.p(Tokens.SPACE_4)
                      .bg(Tokens.SURFACE_SUBTLE)
                      .rounded(Tokens.RADIUS_MD)
                      .overflowX(Overflow.AUTO)
                      .fontSize(Tokens.FONT_SIZE_SM))
          .select(":scope :not(pre) > code", s -> s.fontSize(CssLength.em(0.875)))
          .select(":scope .columns", s -> s.gridAutoFit(CssLength.rem(14)).gap(Tokens.SPACE_6))
          .select(
              ":scope :is(.chip, .status)",
              s ->
                  s.inlineBlock()
                      .px(Tokens.SPACE_1_5)
                      .rounded(Tokens.RADIUS_SM)
                      .bg(Tokens.SURFACE_SUBTLE)
                      .fontSize(Tokens.FONT_SIZE_SM))
          .select(":scope .status", s -> s.fontWeight(700))
          .select(":scope .status.green", s -> s.textColor(Tokens.STATUS_SUCCESS_TEXT))
          .select(":scope .status.red", s -> s.textColor(Tokens.STATUS_DANGER_TEXT))
          .select(":scope .status.yellow", s -> s.textColor(Tokens.STATUS_WARNING_TEXT))
          .select(":scope .status:is(.blue, .purple)", s -> s.textColor(Tokens.STATUS_INFO_TEXT))
          .select(
              ":scope .stand-in",
              s ->
                  s.p(Tokens.SPACE_4)
                      .border(Border.dashed(CssLength.px(1), Tokens.TEXT_MUTED))
                      .textColor(Tokens.TEXT_MUTED));
    }

    @Override
    public TagElement expand(ViewContext context) {
      return content;
    }
  }
}
