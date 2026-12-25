package dev.nthings.tessera.components;

import static dev.nthings.tessera.core.Elements.code;
import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.core.Elements.pre;
import static dev.nthings.tessera.core.Elements.span;
import static dev.nthings.tessera.core.Elements.text;

import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.core.ViewContext;
import dev.nthings.tessera.css.Border;
import dev.nthings.tessera.css.Counter;
import dev.nthings.tessera.css.CssColor;
import dev.nthings.tessera.css.CssContent;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.Overflow;
import dev.nthings.tessera.css.ScopeStyle;
import dev.nthings.tessera.css.Tokens;
import dev.nthings.tessera.css.Tone;
import dev.nthings.tessera.css.WhiteSpace;
import dev.nthings.tessera.internal.components.Syntax;
import dev.nthings.tessera.internal.css.Tint;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/// Source listing in a keyboard-focusable `<pre>`, one `<span class="code-line">` per line. It can
/// show a filename and a language in a header, color the source's syntax, and mark lines as
/// highlighted, added, or deleted. Line numbers are display-only and are not part of the copied
/// text. Create one with [#of(String)] for a source string or [#ofLines(String...)] for lines you
/// already have.
///
/// Without a [#scopeId(String)], the compiler numbers instances `code-block-<n>`.
public final class CodeBlock extends BuiltinScope<CodeBlock> {

  private static final Counter LINE_COUNTER = Counter.named("code-line");

  private final List<String> lines;
  private final Set<Integer> highlightedLines = new LinkedHashSet<>();
  private final Set<Integer> addedLines = new LinkedHashSet<>();
  private final Set<Integer> deletedLines = new LinkedHashSet<>();
  private @Nullable String filename;
  private @Nullable String language;
  private boolean diffAutoDetect = false;
  private boolean plain = false;
  private boolean wrapped = false;

  private CodeBlock(List<String> lines) {
    this.lines = lines;
  }

  /// Creates a block from `code`, splitting lines on `\n`, `\r\n`, or `\r`. A trailing newline adds
  /// an empty last line.
  public static CodeBlock of(String code) {
    var normalized = code.replace("\r\n", "\n").replace('\r', '\n');
    return new CodeBlock(List.of(normalized.split("\n", -1)));
  }

  /// Creates a block with one line per element. An element is not split, so an embedded newline
  /// stays on one numbered line.
  public static CodeBlock ofLines(String... lines) {
    return new CodeBlock(List.of(lines));
  }

  @Override
  public CodeBlock self() {
    return this;
  }

  /// Shows `filename` in the header above the code.
  public CodeBlock filename(String filename) {
    this.filename = filename;
    return this;
  }

  /// Shows `language` as a small pill in the header and colors the source's syntax when the
  /// language is one of `java`, `javascript` (`js`, `jsx`), `typescript` (`ts`, `tsx`), `json`,
  /// `css`, `html` (`xml`, `svg`), `shell` (`sh`, `bash`, `zsh`), `yaml` (`yml`), `python` (`py`)
  /// or `sql`, ignoring case. Each colored span is a `<span class="tok-<kind>">` painted with the
  /// matching `Tokens.SYNTAX_*` color; added and deleted lines keep their own text color.
  public CodeBlock language(String language) {
    this.language = language;
    return this;
  }

  /// Leaves out the line numbers and the language pill, for a short sample that needs neither. The
  /// syntax colors and a [#filename(String)] stay.
  public CodeBlock plain() {
    this.plain = true;
    return this;
  }

  /// Breaks lines longer than the block instead of scrolling them, for prose such as Markdown.
  public CodeBlock wrapped() {
    this.wrapped = true;
    return this;
  }

  /// Highlights the given 1-based line numbers; numbers past the last line have no effect. A line
  /// that is also added or deleted shows that state, with added before deleted before highlighted.
  public CodeBlock highlightLines(int... lineNumbers) {
    Arrays.stream(lineNumbers).forEach(highlightedLines::add);
    return this;
  }

  /// Marks the given 1-based line numbers as added.
  public CodeBlock addedLines(int... lineNumbers) {
    Arrays.stream(lineNumbers).forEach(addedLines::add);
    return this;
  }

  /// Marks the given 1-based line numbers as deleted.
  public CodeBlock deletedLines(int... lineNumbers) {
    Arrays.stream(lineNumbers).forEach(deletedLines::add);
    return this;
  }

  /// Marks a line starting with `+` as added and one starting with `-` as deleted. The marker stays
  /// in the text. Explicit line numbers still apply.
  public CodeBlock diffAutoDetect() {
    this.diffAutoDetect = true;
    return this;
  }

  @Override
  void configureScope(ScopeStyle scope) {
    scope
        .root(s ->
            s.my(Tokens.SPACE_5)
                .rounded(Tokens.RADIUS_LG)
                .border(Border.hairline(Tokens.BORDER_SUBTLE))
                .bg(Tokens.SURFACE_CARD)
                .overflow(Overflow.CLIP))
        .select(
            ":scope > .code-header",
            s ->
                s.flex()
                    .justifyEnd()
                    .itemsCenter()
                    .px(Tokens.SPACE_4)
                    .py(CssLength.rem(0.45))
                    .bg(Tokens.SURFACE_SUBTLE)
                    .borderBlockEnd(Border.hairline(Tokens.BORDER_SUBTLE))
                    .fontSize(Tokens.FONT_SIZE_XS)
                    .textColor(Tokens.TEXT_MUTED))
        .select(
            ":scope > .code-header > .code-filename",
            s -> s.fontWeight(600).textColor(Tokens.TEXT_PRIMARY).me(CssLength.auto()))
        .select(
            ":scope > .code-pre",
            s -> s.py(Tokens.SPACE_3).fontSize(Tokens.FONT_SIZE_SM).lineHeight(1.6))
        .select(":scope .code-lines", s -> s.block())
        .select(
            ":scope .code-line",
            s ->
                s.block()
                    .counterIncrement(LINE_COUNTER)
                    .whiteSpace(WhiteSpace.PRE)
                    .px(Tokens.SPACE_4))
        .select(
            ":scope .is-wrapped .code-line",
            s -> s.whiteSpace(WhiteSpace.PRE_WRAP).overflowWrapAnywhere())
        .select(
            ":scope .code-pre:not(.is-plain) .code-line::before",
            s ->
                s.content(CssContent.counter(LINE_COUNTER))
                    .inlineFlex()
                    .justifyEnd()
                    .inlineSize(CssLength.rem(2))
                    .me(Tokens.SPACE_5)
                    .textColor(Tokens.TEXT_MUTED)
                    .opacity(0.6))
        .select(
            ":scope .code-line.is-highlighted", s -> s.bg(Tint.CODE_HIGHLIGHT.fill(Tone.ACCENT)))
        .select(
            ":scope .code-line.is-add",
            s ->
                s.bg(Tint.CODE_CHANGE.fill(Tone.SUCCESS))
                    .textColor(Tint.CODE_CHANGE.text(Tone.SUCCESS)))
        .select(
            ":scope .code-line.is-del",
            s ->
                s.bg(Tint.CODE_CHANGE.fill(Tone.DANGER))
                    .textColor(Tint.CODE_CHANGE.text(Tone.DANGER)));
    for (var kind : Syntax.Kind.values()) {
      scope.select(":scope ." + kind.cssClass(), s -> s.textColor(kind.color()));
    }
    // Changed lines read in their own color, as a diff does.
    scope.select(
        ":scope .code-line:is(.is-add, .is-del) [class^=\"tok-\"]",
        s -> s.textColor(CssColor.currentColor()));
  }

  @Override
  TagElement expand(ViewContext context) {
    var wrapper = div().attr("class", "code-block-wrapper");
    if (filename != null || (language != null && !plain)) {
      var header = div().attr("class", "code-header");
      if (filename != null) {
        header.child(span().attr("class", "code-filename").text(filename));
      }
      if (language != null && !plain) {
        header.child(Badge.of(language).variant(Variant.OUTLINE).pill().size(Size.SM));
      }
      wrapper.child(header);
    }

    return wrapper.child(
        pre()
            .attr("class", "code-pre" + (plain ? " is-plain" : "") + (wrapped ? " is-wrapped" : ""))
            .tabIndex(0)
            .fontFamily(Tokens.FONT_MONO)
            .overflowX(Overflow.AUTO)
            .counterReset(LINE_COUNTER)
            .child(code().attr("class", "code-lines").children(lineElements())));
  }

  private List<TagElement> lineElements() {
    var tokens =
        language == null
            ? List.<Syntax.Span>of()
            : Syntax.highlight(language, String.join("\n", lines));
    var elements = new ArrayList<TagElement>();
    var next = 0;
    var start = 0;
    for (var line : lines) {
      var element = span().attr("class", lineClass(elements.size() + 1, line));
      var end = start + line.length();
      var at = start;
      while (next < tokens.size() && tokens.get(next).start() < end) {
        var token = tokens.get(next);
        var from = Math.max(token.start(), start);
        var to = Math.min(token.end(), end);
        if (from > at) {
          element.child(text(line.substring(at - start, from - start)));
        }
        if (to > from) {
          element.child(
              span()
                  .attr("class", token.kind().cssClass())
                  .text(line.substring(from - start, to - start)));
          at = to;
        }
        if (token.end() > end) {
          // The token crosses the line break and continues on the next line.
          break;
        }
        next++;
      }
      if (at < end) {
        element.child(text(line.substring(at - start)));
      } else if (line.isEmpty()) {
        element.text(" ");
      }
      elements.add(element);
      start = end + 1;
    }
    return elements;
  }

  private String lineClass(int number, String line) {
    if (addedLines.contains(number) || (diffAutoDetect && line.startsWith("+"))) {
      return "code-line is-add";
    }
    if (deletedLines.contains(number) || (diffAutoDetect && line.startsWith("-"))) {
      return "code-line is-del";
    }
    return highlightedLines.contains(number) ? "code-line is-highlighted" : "code-line";
  }
}
