package dev.nthings.site.lab.adf;

import dev.nthings.adf4j.ast.*;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/// The adf4j builder code that makes a node, using the static imports of [Adf].
///
/// A node or mark that has no builder, such as an unknown one, is written as a comment.
public final class JavaText {
  private static final int LINE = 68;

  private JavaText() {}

  public static String of(AdfNode node) {
    return node(node).print(0);
  }

  public static String of(AdfDocument document) {
    return call("doc", document.content()).print(0);
  }

  /// A call with its arguments, or a literal when `arguments` is `null`.
  private record Code(String text, List<Code> arguments, String suffix) {

    static Code literal(String text) {
      return new Code(text, List.of(), "");
    }

    String print(int indent) {
      if (!text.endsWith("(")) {
        return text;
      }
      var line = flat();
      if (indent + line.length() <= LINE || arguments.isEmpty()) {
        return line;
      }
      var pad = "\n" + " ".repeat(indent + 4);
      return arguments.stream()
          .map(argument -> pad + argument.print(indent + 4))
          .collect(Collectors.joining(",", text, ")" + suffix));
    }

    private String flat() {
      return text.endsWith("(")
          ? arguments.stream().map(Code::flat).collect(Collectors.joining(", ", text, ")" + suffix))
          : text;
    }

    Code with(String call) {
      return new Code(text, arguments, suffix + call);
    }
  }

  private static Code call(String name, List<? extends AdfNode> content, Code... first) {
    var arguments = new ArrayList<>(List.of(first));
    content.forEach(child -> arguments.add(node(child)));
    return new Code(name + "(", arguments, "");
  }

  private static Code call(String name, Code... arguments) {
    return new Code(name + "(", List.of(arguments), "");
  }

  /// `name("text")` when the content is one plain text, as the builders allow.
  private static Code textual(String name, List<? extends AdfNode> content, Code... first) {
    if (content.size() == 1 && content.getFirst() instanceof Text text && text.marks().isEmpty()) {
      var arguments = new ArrayList<>(List.of(first));
      arguments.add(string(text.text()));
      return new Code(name + "(", arguments, "");
    }
    return call(name, content, first);
  }

  /// `name("text")` when the content is one paragraph of plain text.
  private static Code wrapping(String name, List<? extends AdfNode> content, Code... first) {
    return content.size() == 1
            && content.getFirst() instanceof Paragraph paragraph
            && paragraph.marks().isEmpty()
            && paragraph.content().size() == 1
            && paragraph.content().getFirst() instanceof Text text
            && text.marks().isEmpty()
        ? textual(name, paragraph.content(), first)
        : call(name, content, first);
  }

  private static Code node(AdfNode node) {
    return switch (node) {
      case AdfDocument document -> call("doc", document.content());
      case Paragraph paragraph -> textual("paragraph", paragraph.content());
      case Heading heading -> textual("heading", heading.content(), number(heading.level()));
      case Blockquote quote -> wrapping("blockquote", quote.content());
      case CodeBlock code ->
          code.language() == null
              ? call("codeBlock", string(code.text()))
              : call("codeBlock", string(code.language()), string(code.text()));
      case Panel panel ->
          wrapping(
              "panel",
              panel.content(),
              Code.literal(
                  "PanelType."
                      + (panel.panelType() == null ? PanelType.INFO : panel.panelType()).name()));
      case Rule _ -> call("rule");
      case BulletList list -> call("bulletList", list.content());
      case OrderedList list ->
          list.order() == 1
              ? call("orderedList", list.content())
              : call("orderedList", list.content()).with(".withOrder(" + list.order() + ")");
      case ListItem item -> wrapping("listItem", item.content());
      case TaskList list -> call("taskList", list.content());
      case TaskItem item -> textual("taskItem", item.content(), state(item.state()));
      case BlockTaskItem item -> call("blockTaskItem", item.content(), state(item.state()));
      case DecisionList list -> call("decisionList", list.content());
      case DecisionItem item -> textual("decisionItem", item.content());
      case Table table -> call("table", table.content());
      case TableRow row -> call("tableRow", row.content());
      case TableCell cell -> {
        var code = wrapping(cell.header() ? "tableHeader" : "tableCell", cell.content());
        code = cell.colspan() > 1 ? code.with(".withColspan(" + cell.colspan() + ")") : code;
        yield cell.rowspan() > 1 ? code.with(".withRowspan(" + cell.rowspan() + ")") : code;
      }
      case MediaSingle media -> call("mediaSingle", media.content());
      case MediaGroup media -> call("mediaGroup", media.content());
      case Media media -> media(media, "media", "externalMedia");
      case MediaInline media -> media(media, "mediaInline", "mediaInline");
      case Caption caption -> textual("caption", caption.content());
      case Expand expand -> wrapping("expand", expand.content(), string(expand.title()));
      case NestedExpand expand ->
          wrapping("nestedExpand", expand.content(), string(expand.title()));
      case LayoutSection section -> call("layoutSection", section.content());
      case LayoutColumn column ->
          call("layoutColumn", column.content(), Code.literal(decimal(column.width())));
      case Extension extension -> extension(extension, "extension");
      case InlineExtension extension -> extension(extension, "inlineExtension");
      case BodiedExtension extension ->
          call(
              "bodiedExtension",
              extension.content(),
              string(extension.extensionType()),
              string(extension.extensionKey()));
      case BlockCard card -> call("blockCard", string(card.url()));
      case EmbedCard card ->
          call(
              "embedCard",
              string(card.url()),
              Code.literal(
                  "MediaLayout."
                      + (card.layout() == null ? MediaLayout.CENTER : card.layout()).name()));
      case InlineCard card -> call("inlineCard", string(card.url()));
      case SyncBlock block -> call("syncBlock", string(block.resourceId()));
      case Text text -> {
        var arguments = new ArrayList<Code>();
        arguments.add(string(text.text()));
        text.marks().forEach(mark -> arguments.add(Code.literal(mark(mark))));
        yield new Code("text(", arguments, "");
      }
      case HardBreak _ -> call("hardBreak");
      case Mention mention -> call("mention", string(mention.id()), string(mention.text()));
      case Emoji emoji -> call("emoji", string(emoji.shortName()));
      case Date date -> call("date", Code.literal(localDate(date)));
      case Status status ->
          call(
              "status",
              string(status.text()),
              Code.literal(
                  "StatusColor."
                      + (status.color() == null ? StatusColor.NEUTRAL : status.color()).name()));
      case Placeholder placeholder -> call("placeholder", string(placeholder.text()));
      default -> Code.literal("/* " + node.type() + " has no builder */");
    };
  }

  private static Code media(AdfMedia media, String attached, String external) {
    return media.url() != null
        ? call(external, string(media.url()))
        : call(attached, string(media.id()), string(media.collection()));
  }

  private static Code extension(AdfExtension extension, String name) {
    return call(name, string(extension.extensionType()), string(extension.extensionKey()));
  }

  private static String mark(AdfMark mark) {
    return switch (mark) {
      case Strong _ -> "strong()";
      case Em _ -> "em()";
      case dev.nthings.adf4j.ast.Code _ -> "code()";
      case Strike _ -> "strike()";
      case Underline _ -> "underline()";
      case Link link -> "link(" + quoted(link.href()) + ")";
      case SubSup level -> "sup".equals(level.subSupType()) ? "sup()" : "sub()";
      case TextColor color -> "textColor(" + quoted(color.color()) + ")";
      case BackgroundColor color -> "backgroundColor(" + quoted(color.color()) + ")";
      default -> "/* " + mark.type() + " */";
    };
  }

  private static Code state(@org.jspecify.annotations.Nullable TaskState state) {
    return Code.literal("TaskState." + (state == null ? TaskState.TODO : state).name());
  }

  private static String localDate(Date date) {
    try {
      var day =
          Instant.ofEpochMilli(Long.parseLong(String.valueOf(date.timestamp())))
              .atZone(ZoneOffset.UTC)
              .toLocalDate();
      return "LocalDate.of("
          + day.getYear()
          + ", "
          + day.getMonthValue()
          + ", "
          + day.getDayOfMonth()
          + ")";
    } catch (RuntimeException _) {
      return "/* no timestamp */ null";
    }
  }

  private static String decimal(double value) {
    return value == Math.rint(value) ? Long.toString((long) value) : Double.toString(value);
  }

  private static Code number(int value) {
    return Code.literal(Integer.toString(value));
  }

  private static Code string(@org.jspecify.annotations.Nullable String value) {
    return Code.literal(quoted(value));
  }

  private static String quoted(@org.jspecify.annotations.Nullable String value) {
    if (value == null) {
      return "null";
    }
    if (value.contains("\n")) {
      return "\"\"\"\n" + value.replace("\\", "\\\\").replace("\"\"\"", "\\\"\"\"") + "\"\"\"";
    }
    return '"' + value.replace("\\", "\\\\").replace("\"", "\\\"") + '"';
  }
}
