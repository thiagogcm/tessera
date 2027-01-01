package dev.nthings.tessera.internal.engine;

import dev.nthings.tessera.core.CustomElement;
import dev.nthings.tessera.core.HtmlTag;
import dev.nthings.tessera.core.InputType;
import dev.nthings.tessera.core.MathTag;
import dev.nthings.tessera.core.SvgTag;
import dev.nthings.tessera.diagnostic.Location;
import dev.nthings.tessera.internal.diagnostic.DiagnosticSink;
import dev.nthings.tessera.internal.engine.LinkedNode.Tag;
import dev.nthings.tessera.internal.engine.LinkedNode.Text;
import java.util.List;
import org.jspecify.annotations.Nullable;

/// Reports elements that an HTML parser moves, splits or drops because of the elements around them,
/// so a page would hold another tree than its author wrote. Nesting that HTML forbids but parsers
/// keep, such as an `<li>` in a `<div>`, is left alone.
final class NestingRules {
  private static final String RULE = "invalid-nesting";

  private final DiagnosticSink reporter;

  /// Whether the top level is the `<body>` of a page. The element around a mounted root is unknown.
  private final boolean document;

  private NestingRules(boolean document, DiagnosticSink reporter) {
    this.document = document;
    this.reporter = reporter;
  }

  static void check(List<? extends LinkedNode<?>> body, boolean document, DiagnosticSink reporter) {
    new NestingRules(document, reporter).visit(body, null, Open.NONE);
  }

  /// The open elements that a start tag can close, each null once another element shields it.
  private record Open(boolean paragraph, boolean form, boolean item, boolean description) {
    static final Open NONE = new Open(false, false, false, false);

    Open within(HtmlTag tag) {
      if (tag == HtmlTag.TEMPLATE) {
        return NONE;
      }
      var inParagraph = tag == HtmlTag.P || (paragraph && !shieldsParagraph(tag));
      var inForm = form || tag == HtmlTag.FORM;
      var transparent = isTransparent(tag);
      var inItem = tag == HtmlTag.LI || (item && transparent);
      var inDescription = isDescription(tag) || (description && transparent);
      return inParagraph == paragraph
              && inForm == form
              && inItem == item
              && inDescription == description
          ? this
          : new Open(inParagraph, inForm, inItem, inDescription);
    }
  }

  private void visit(List<? extends LinkedNode<?>> nodes, @Nullable Tag<?> parent, Open open) {
    for (var node : nodes) {
      switch (node) {
        case LinkedNode.Special<?> _ -> {}
        case Text(var text) -> {
          if (parent != null && isTablePart(parent) && !text.isBlank()) {
            reportMoved(parent.location(), "Text", parent);
          }
        }
        case LinkedNode.Group<?> group -> visit(group.children(), parent, open);
        case Tag<?> tag -> {
          check(tag, parent, open);
          // SVG content follows other parsing rules, and rejects HTML with a rule of its own.
          if (!tag.children().isEmpty() && tag.tag() != SvgTag.SVG) {
            visit(
                tag.children(),
                tag,
                switch (tag.tag()) {
                  case HtmlTag html -> open.within(html);
                  // HTML inside a formula closes nothing outside it but a form.
                  case MathTag _ -> new Open(false, open.form(), false, false);
                  case CustomElement _, SvgTag _ -> open;
                });
          }
        }
      }
    }
  }

  private void check(Tag<?> tag, @Nullable Tag<?> parent, Open open) {
    var html = tag.tag() instanceof HtmlTag known ? known : null;
    if (html != null && !isPlaced(html, parent)) {
      reporter.report(
          tag.location(),
          RULE,
          "<"
              + html.tagName()
              + "> is placed in "
              + (parent == null ? "the page body" : "a <" + parent.tag().tagName() + ">")
              + ", where HTML parsers drop its tag and keep only its content",
          "Place it in " + tableParents(html) + ".");
      return;
    }
    if (parent != null && isTablePart(parent) && !isTableContent(tag, parent)) {
      reportMoved(tag.location(), "<" + tag.tag().tagName() + ">", parent);
      return;
    }
    if (html == null) {
      return;
    }
    if (open.paragraph() && closesParagraph(html)) {
      reporter.report(
          tag.location(),
          RULE,
          "<" + html.tagName() + "> is inside a <p>, which HTML parsers close before it",
          "Use a <div> in place of the outer <p>, or place this element after the paragraph."
              + " Markdown text brings its own paragraphs.");
    } else if (parent != null && html.headingLevel() > 0 && parent.tag().headingLevel() > 0) {
      reportClosed(tag, parent.tag().tagName(), "Place the headings one after the other.");
    } else if (html == HtmlTag.FORM && open.form()) {
      reporter.report(
          tag.location(),
          RULE,
          "<form> is inside another <form>, so HTML parsers drop its tag and its controls join the"
              + " outer form",
          "Place the forms side by side. A control can join a form elsewhere on the page with a"
              + " form attribute.");
    } else if (html == HtmlTag.LI && open.item()) {
      reportClosed(tag, "li", "Place it in a <ul> or <ol> inside the outer item.");
    } else if (isDescription(html) && open.description()) {
      reportClosed(tag, "dt> or <dd", "Place it beside the outer one, or in a <dl> inside it.");
    }
  }

  private void reportClosed(Tag<?> tag, String outer, String fix) {
    reporter.report(
        tag.location(),
        RULE,
        "<"
            + tag.tag().tagName()
            + "> is inside a <"
            + outer
            + ">, which HTML parsers close before it",
        fix);
  }

  private void reportMoved(Location location, String content, Tag<?> parent) {
    reporter.report(
        location,
        RULE,
        content
            + " is placed directly in a <"
            + parent.tag().tagName()
            + ">, so HTML parsers move it in front of the table",
        "Place it in a <td>, <th> or <caption>.");
  }

  /// Whether `tag` is an element of a table that holds only rows, cells or columns.
  private static boolean isTablePart(Tag<?> tag) {
    return tag.tag() instanceof HtmlTag html
        && switch (html) {
          case TABLE, THEAD, TBODY, TFOOT, TR, COLGROUP -> true;
          default -> false;
        };
  }

  /// Whether a parser keeps `tag` directly in the table element `parent`.
  private static boolean isTableContent(Tag<?> tag, Tag<?> parent) {
    if (!(tag.tag() instanceof HtmlTag html)) {
      return false;
    }
    return switch (html) {
      case CAPTION, COLGROUP, COL, THEAD, TBODY, TFOOT, TR, TH, TD, TEMPLATE -> true;
      case STYLE -> parent.tag() != HtmlTag.COLGROUP;
      case INPUT ->
          parent.tag() != HtmlTag.COLGROUP
              && ControlSemantics.inputType(tag.attributes()) == InputType.HIDDEN;
      default -> false;
    };
  }

  /// Whether `tag` is no table element, or `parent` is one that takes it. A `<template>` takes any.
  private boolean isPlaced(HtmlTag tag, @Nullable Tag<?> parent) {
    if (parent == null ? !document : parent.tag() == HtmlTag.TEMPLATE) {
      return true;
    }
    var around = parent == null ? null : parent.tag();
    return switch (tag) {
      case CAPTION, COLGROUP, THEAD, TBODY, TFOOT -> around == HtmlTag.TABLE;
      case COL -> around == HtmlTag.COLGROUP;
      case TR ->
          around == HtmlTag.TABLE
              || around == HtmlTag.THEAD
              || around == HtmlTag.TBODY
              || around == HtmlTag.TFOOT;
      case TH, TD -> around == HtmlTag.TR;
      default -> true;
    };
  }

  private static String tableParents(HtmlTag tag) {
    return switch (tag) {
      case COL -> "a <colgroup>";
      case TR -> "a <thead>, <tbody> or <tfoot>";
      case TH, TD -> "a <tr>";
      default -> "a <table>";
    };
  }

  private static boolean isDescription(HtmlTag tag) {
    return tag == HtmlTag.DT || tag == HtmlTag.DD;
  }

  /// Whether the start tag of `tag` ends an open `<p>`.
  private static boolean closesParagraph(HtmlTag tag) {
    return switch (tag) {
      case ARTICLE,
          ASIDE,
          BLOCKQUOTE,
          DD,
          DETAILS,
          DIALOG,
          DIV,
          DL,
          DT,
          FIELDSET,
          FIGCAPTION,
          FIGURE,
          FOOTER,
          FORM,
          H1,
          H2,
          H3,
          H4,
          H5,
          H6,
          HEADER,
          HGROUP,
          HR,
          LI,
          MAIN,
          NAV,
          OL,
          P,
          PRE,
          SEARCH,
          SECTION,
          SUMMARY,
          TABLE,
          UL ->
          true;
      default -> false;
    };
  }

  /// Whether a `<p>` around `tag` stays open for whatever `tag` holds.
  private static boolean shieldsParagraph(HtmlTag tag) {
    return switch (tag) {
      case BUTTON, CAPTION, SELECT, TABLE, TD, TH -> true;
      default -> false;
    };
  }

  /// Whether a list or description item inside `tag` still closes the one around it.
  private static boolean isTransparent(HtmlTag tag) {
    return switch (tag) {
      case A,
          AUDIO,
          CANVAS,
          CODE,
          DATALIST,
          DEL,
          DIALOG,
          DIV,
          EM,
          INS,
          KBD,
          LABEL,
          LEGEND,
          MARK,
          OPTGROUP,
          OPTION,
          OUTPUT,
          P,
          PICTURE,
          S,
          SELECTEDCONTENT,
          SLOT,
          SMALL,
          SPAN,
          STRONG,
          SUB,
          SUP,
          TIME,
          U,
          VIDEO ->
          true;
      default -> false;
    };
  }
}
