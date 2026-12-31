package dev.nthings.tessera.components;

import static dev.nthings.tessera.core.Elements.code;
import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.core.Elements.pre;
import static dev.nthings.tessera.core.Elements.span;
import static dev.nthings.tessera.core.Elements.text;

import dev.nthings.tessera.core.ElementRef;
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
import dev.nthings.tessera.css.UnderlineStyle;
import dev.nthings.tessera.css.WhiteSpace;
import dev.nthings.tessera.internal.components.Syntax;
import dev.nthings.tessera.internal.components.Tints;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.NavigableMap;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.IntStream;
import org.jspecify.annotations.Nullable;

/// Source listing in a keyboard-focusable `<pre>`, one `<span class="code-line">` per line. It can
/// show a filename and a language in a header, color the source's syntax, and mark lines as
/// highlighted, added, or deleted. [#annotate(int, int, TagElement)] links or describes a part of
/// the code. Line numbers are display-only and are not part of the copied text. Create one with
/// [#of(String)] for a source string or [#ofLines(String...)] for lines you already have.
///
/// Without a [#scopeId(String)], the compiler numbers instances `code-block-<n>`.
public final class CodeBlock extends BuiltinScope<CodeBlock> {

  /// The filename and language bar inside this component's scope.
  public static final ComponentPart<CodeBlock> HEADER =
      new ComponentPart<>(":scope > .code-header");

  /// The focusable source area inside this component's scope.
  public static final ComponentPart<CodeBlock> PRE = new ComponentPart<>(":scope > .code-pre");

  /// Each line of code inside this component's scope.
  public static final ComponentPart<CodeBlock> LINE = new ComponentPart<>(":scope .code-line");

  /// Lines marked with [#highlightLines(int...)] inside this component's scope.
  public static final ComponentPart<CodeBlock> HIGHLIGHTED_LINE =
      new ComponentPart<>(LINE.selector() + ".is-highlighted");

  /// Controls supplied by a document decorator, in the header or on a separate row.
  public static final ComponentPart<CodeBlock> TOOLBAR =
      new ComponentPart<>(":scope .code-toolbar");

  private static final Counter LINE_COUNTER = Counter.named("code-line");

  private final int[] lineEnds;
  private final String source;
  private final Set<Integer> highlightedLines = new LinkedHashSet<>();
  private final Set<Integer> addedLines = new LinkedHashSet<>();
  private final Set<Integer> deletedLines = new LinkedHashSet<>();
  private final NavigableMap<Integer, Annotation> annotations = new TreeMap<>();
  private @Nullable String filename;
  private @Nullable String language;
  private boolean diffAutoDetect = false;
  private boolean plain = false;
  private boolean wrapped = false;

  /// An element around the code up to the offset `end`.
  private record Annotation(int end, TagElement element) {}

  private CodeBlock(String source, int[] lineEnds) {
    super(CodeBlock::styles);
    this.source = source;
    this.lineEnds = lineEnds;
  }

  /// The source used for highlighting and annotation offsets, with LF line endings.
  public String source() {
    return source;
  }

  /// Whether the listing initially wraps long lines.
  public boolean isWrapped() {
    return wrapped;
  }

  private static String normalize(String code) {
    return code.replace("\r\n", "\n").replace('\r', '\n');
  }

  /// Creates a block from `code`, splitting lines on `\n`, `\r\n`, or `\r`. A trailing newline adds
  /// an empty last line.
  public static CodeBlock of(String code) {
    var normalized = normalize(code);
    var ends =
        IntStream.rangeClosed(0, normalized.length())
            .filter(i -> i == normalized.length() || normalized.charAt(i) == '\n')
            .toArray();
    return new CodeBlock(normalized, ends);
  }

  /// Creates a block with one line per element. An element is not split, so an embedded newline
  /// stays on one numbered line.
  public static CodeBlock ofLines(String... lines) {
    var source = new StringBuilder();
    var ends = new int[lines.length];
    for (int i = 0; i < lines.length; i++) {
      if (i > 0) {
        source.append('\n');
      }
      source.append(normalize(lines[i]));
      ends[i] = source.length();
    }
    return new CodeBlock(source.toString(), ends);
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

  /// Puts the code between two offsets inside `element`, after the children it has. Use it to link
  /// a name to its documentation or to add a [TagElement#tooltip(ElementBlock)] with its type. The
  /// offsets count from the start of the source, where each line break is one character, and `end`
  /// is exclusive. The syntax colors stay, and a link is underlined with dots instead of colored.
  ///
  /// An annotation holds at least one character, stays on one line and does not overlap another
  /// one. Otherwise this method throws an [IllegalArgumentException].
  public CodeBlock annotate(int start, int end, TagElement element) {
    // A line separator itself cannot start an annotation.
    int index = Arrays.binarySearch(lineEnds, start);
    int row = -index - 1;
    if (start < 0 || start >= end || index >= 0 || row >= lineEnds.length || end > lineEnds[row]) {
      throw new IllegalArgumentException(
          "Annotation %d to %d is not a part of one line".formatted(start, end));
    }
    var before = annotations.lowerEntry(end);
    if (before != null && before.getValue().end() > start) {
      throw new IllegalArgumentException(
          "Annotation %d to %d overlaps the one at %d".formatted(start, end, before.getKey()));
    }
    annotations.put(start, new Annotation(end, element));
    return this;
  }

  private static void styles(ScopeStyle scope) {
    scope
        .root(s ->
            s.my(Tokens.SPACE_5)
                .rounded(Tokens.RADIUS_LG)
                .border(Border.hairline(Tokens.BORDER_SUBTLE))
                .bg(Tokens.SURFACE_CARD)
                .overflow(Overflow.CLIP))
        .select(
            HEADER.selector(),
            s ->
                s.flex()
                    .flexWrap()
                    .justifyEnd()
                    .itemsCenter()
                    .gap(Tokens.SPACE_2)
                    .px(Tokens.SPACE_4)
                    .py(CssLength.rem(0.45))
                    .bg(Tokens.SURFACE_SUBTLE)
                    .borderBlockEnd(Border.hairline(Tokens.BORDER_SUBTLE))
                    .fontSize(Tokens.FONT_SIZE_XS)
                    .textColor(Tokens.TEXT_MUTED))
        .select(
            ":scope > .code-header > .code-filename",
            s -> s.fontWeight(600).textColor(Tokens.TEXT_PRIMARY).me(CssLength.auto()))
        // Before the rule of the toolbar part, so that a refinement of the part wins.
        .select(":scope > .code-toolbar", s -> s.p(Tokens.SPACE_2))
        .select(
            TOOLBAR.selector(),
            s -> s.flex().flexWrap().itemsCenter().justifyEnd().gap(Tokens.SPACE_2))
        .select(
            PRE.selector(),
            s ->
                s.py(Tokens.SPACE_3)
                    .fontFamily(Tokens.FONT_MONO)
                    .fontSize(Tokens.FONT_SIZE_SM)
                    .lineHeight(1.6)
                    .overflowX(Overflow.AUTO)
                    .counterReset(LINE_COUNTER))
        .select(":scope .code-lines", s -> s.block())
        .select(":scope .code-line:empty", s -> s.minBlockSize(CssLength.lh(1)))
        .select(
            LINE.selector(),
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
            ":scope .code-line > a",
            s ->
                s.textColor(CssColor.currentColor())
                    .underline(UnderlineStyle.DOTTED, Tokens.TEXT_MUTED))
        // A tooltip in the code is prose.
        .select(
            ":scope .code-line > [role=\"tooltip\"]",
            s -> s.fontFamily(Tokens.FONT_BODY).whiteSpace(WhiteSpace.NORMAL))
        .select(HIGHLIGHTED_LINE.selector(), s -> s.bg(Tints.CODE_HIGHLIGHT.fill(Tone.ACCENT)))
        .select(
            ":scope .code-line.is-add",
            s ->
                s.bg(Tints.CODE_CHANGE.fill(Tone.SUCCESS))
                    .textColor(Tints.CODE_CHANGE.text(Tone.SUCCESS)))
        .select(
            ":scope .code-line.is-del",
            s ->
                s.bg(Tints.CODE_CHANGE.fill(Tone.DANGER))
                    .textColor(Tints.CODE_CHANGE.text(Tone.DANGER)));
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
    return listing(null, false, null);
  }

  TagElement listing(@Nullable TagElement toolbar, boolean separate, @Nullable ElementRef target) {
    var wrapper = div().attr("class", "code-block-wrapper");
    if (filename != null || (language != null && !plain) || (toolbar != null && !separate)) {
      var header = div().attr("class", "code-header");
      if (filename != null) {
        header.child(span().attr("class", "code-filename").text(filename));
      }
      if (language != null && !plain) {
        header.child(Badge.of(language).variant(Variant.OUTLINE).pill().size(Size.SM));
      }
      if (toolbar != null && !separate) {
        header.child(toolbar);
      }
      wrapper.child(header);
    }

    if (toolbar != null && separate) {
      wrapper.child(toolbar);
    }
    var area =
        pre()
            .attr("class", "code-pre" + (plain ? " is-plain" : "") + (wrapped ? " is-wrapped" : ""))
            .tabIndex(0)
            .child(listingLines());
    if (target != null) {
      area.id(target);
    }
    return wrapper.child(area);
  }

  private TagElement listingLines() {
    var painter =
        new Painter(source, language == null ? List.of() : Syntax.highlight(language, source));
    var listing = code().attr("class", "code-lines");
    var pending = annotations.entrySet().iterator();
    var annotation = pending.hasNext() ? pending.next() : null;
    var start = 0;
    for (int i = 0; i < lineEnds.length; i++) {
      var element = span().attr("class", lineClass(i + 1, start));
      var end = lineEnds[i];
      while (annotation != null && annotation.getKey() < end) {
        painter.paint(element, annotation.getKey());
        // The caller may still hold the element, and a block may expand more than once.
        var annotated = annotation.getValue().element().toTagElement();
        painter.paint(annotated, annotation.getValue().end());
        element.child(annotated);
        annotation = pending.hasNext() ? pending.next() : null;
      }
      painter.paint(element, end);
      painter.skipLineBreak();
      listing.child(element);
      start = end + 1;
    }
    return listing;
  }

  /// Writes a source from its start to its end, in the colors of its syntax.
  private static final class Painter {
    private final String source;
    private final List<Syntax.Span> tokens;
    private int next = 0;
    private int at = 0;

    Painter(String source, List<Syntax.Span> tokens) {
      this.source = source;
      this.tokens = tokens;
    }

    /// Appends the source up to `end` to `host`.
    void paint(TagElement host, int end) {
      while (next < tokens.size() && tokens.get(next).start() < end) {
        var token = tokens.get(next);
        plain(host, token.start());
        var to = Math.min(token.end(), end);
        if (to > at) {
          host.child(span().attr("class", token.kind().cssClass()).text(source.substring(at, to)));
          at = to;
        }
        if (token.end() > end) {
          // The token continues on the next line or outside an annotation.
          return;
        }
        next++;
      }
      plain(host, end);
    }

    void skipLineBreak() {
      at++;
    }

    private void plain(TagElement host, int end) {
      if (end > at) {
        host.child(text(source.substring(at, end)));
        at = end;
      }
    }
  }

  private String lineClass(int number, int start) {
    if (addedLines.contains(number) || (diffAutoDetect && source.startsWith("+", start))) {
      return "code-line is-add";
    }
    if (deletedLines.contains(number) || (diffAutoDetect && source.startsWith("-", start))) {
      return "code-line is-del";
    }
    return highlightedLines.contains(number) ? "code-line is-highlighted" : "code-line";
  }
}
