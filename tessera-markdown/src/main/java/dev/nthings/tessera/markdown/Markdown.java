package dev.nthings.tessera.markdown;

import com.google.errorprone.annotations.CheckReturnValue;
import dev.nthings.tessera.components.Callout;
import dev.nthings.tessera.components.CodeBlock;
import dev.nthings.tessera.core.Content;
import dev.nthings.tessera.diagnostic.ContentOrigin;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import org.commonmark.Extension;
import org.commonmark.ext.autolink.AutolinkExtension;
import org.commonmark.ext.footnotes.FootnotesExtension;
import org.commonmark.ext.front.matter.YamlFrontMatterExtension;
import org.commonmark.ext.front.matter.parser.RawContentParser;
import org.commonmark.ext.gfm.alerts.AlertsExtension;
import org.commonmark.ext.gfm.strikethrough.StrikethroughExtension;
import org.commonmark.ext.gfm.tables.TablesExtension;
import org.commonmark.ext.image.attributes.ImageAttributesExtension;
import org.commonmark.ext.task.list.items.TaskListItemsExtension;
import org.commonmark.node.Document;
import org.commonmark.parser.IncludeSourceSpans;
import org.commonmark.parser.Parser;
import org.jspecify.annotations.Nullable;

/// Parses Markdown into a [MarkdownPage]. The syntax is CommonMark with the GitHub Flavored
/// Markdown extensions: tables, strikethrough, task lists, autolinks, footnotes (including inline
/// `^[notes]`), and alerts such as `> [!NOTE]` (with custom titles and nesting). Two more
/// extensions read YAML front matter and image sizes written as `![alt](src){width=640
/// height=480}`.
///
/// The body is built from Tessera elements rather than an HTML string:
///
/// | Markdown | Tessera |
/// | --- | --- |
/// | Heading | [dev.nthings.tessera.components.Heading] with a GitHub-style id, in the page outline |
/// | Fenced or indented code | [dev.nthings.tessera.components.CodeBlock], or a [Fence] renderer |
/// | Alert | [dev.nthings.tessera.components.Callout] |
/// | Footnote | [dev.nthings.tessera.document.components.Footnote] |
/// | Image | [dev.nthings.tessera.components.Image] |
/// | Table | Native `<table>` markup with column alignment |
/// | Raw HTML | [dev.nthings.tessera.document.Documents#rawHtml(String)], without escaping |
///
/// Links keep their `href`, so site link validation checks them; [#withUrlResolver(UnaryOperator)]
/// can rewrite them first, for example from `guide.md` to `/guide/`. Raw HTML is trusted: parse
/// only Markdown you control.
///
/// A `Markdown` value is immutable and safe to share; each `with` method returns a new one.
public final class Markdown {

  private static final Parser PARSER =
      Parser.builder()
          .extensions(extensions())
          .includeSourceSpans(IncludeSourceSpans.BLOCKS_AND_INLINES)
          .build();

  private final Settings settings;

  /// The options of one [Markdown], assigned only before the value that holds them exists.
  static final class Settings {
    Map<String, Function<Fence, ? extends Content>> fences = Map.of();
    Function<Fence, ? extends Content> code = Markdown::codeBlock;
    UnaryOperator<String> urlResolver = UnaryOperator.identity();
    @Nullable UnaryOperator<String> permalinks;
    @Nullable Function<Callout.Kind, String> alertTitles;
    String doneLabel = "Done";
    String notDoneLabel = "Not done";
    String headingIdPrefix = "";
    boolean smartPunctuation;
    @Nullable ContentOrigin origin;

    private Settings() {}

    private Settings(Settings other) {
      this.fences = other.fences;
      this.code = other.code;
      this.urlResolver = other.urlResolver;
      this.permalinks = other.permalinks;
      this.alertTitles = other.alertTitles;
      this.doneLabel = other.doneLabel;
      this.notDoneLabel = other.notDoneLabel;
      this.headingIdPrefix = other.headingIdPrefix;
      this.smartPunctuation = other.smartPunctuation;
      this.origin = other.origin;
    }
  }

  private Markdown(Settings settings) {
    this.settings = settings;
  }

  /// A copy with `change` applied to its settings.
  private Markdown with(Consumer<Settings> change) {
    var copy = new Settings(settings);
    change.accept(copy);
    return new Markdown(copy);
  }

  private static CodeBlock codeBlock(Fence fence) {
    var block = CodeBlock.of(fence.code());
    return fence.language().isEmpty() ? block : block.language(fence.language());
  }

  /// Markdown with no fence renderers and URLs kept as written.
  public static Markdown of() {
    return new Markdown(new Settings());
  }

  /// Content written as Markdown inside Java code, such as `md("Redux **works** with any UI")`. A
  /// paragraph becomes a `<p>`, so place the result in a parent that accepts one, such as
  /// `div(...)`. Diagnostics name it by its first words.
  public static Content md(String source) {
    var start = source.strip().lines().findFirst().orElse("");
    var words = start.length() > 40 ? start.substring(0, 40) + "..." : start;
    return of().parse("md(\"" + words + "\")", source).body();
  }

  /// Returns a copy that renders fenced code blocks of `language`, such as `mermaid`, with
  /// `renderer` instead of a [dev.nthings.tessera.components.CodeBlock]. The language is matched
  /// against the first word of the info string, ignoring case. A later renderer for the same
  /// language replaces the earlier one. Throws IllegalArgumentException if `language` is blank.
  @CheckReturnValue
  public Markdown withFence(String language, Function<Fence, ? extends Content> renderer) {
    if (language.isBlank()) {
      throw new IllegalArgumentException("Fence language cannot be blank");
    }
    var fences = new HashMap<>(settings.fences);
    fences.put(language.strip().toLowerCase(Locale.ROOT), renderer);
    return with(s -> s.fences = Map.copyOf(fences));
  }

  /// Returns a copy that renders every other fenced or indented code block with `renderer` instead
  /// of a default [dev.nthings.tessera.components.CodeBlock], such as to leave out its line numbers
  /// or to add a copy button. An indented block has an empty language. Renderers set with
  /// [#withFence(String, Function)] still come first.
  @CheckReturnValue
  public Markdown withCode(Function<Fence, ? extends Content> renderer) {
    return with(s -> s.code = renderer);
  }

  /// Returns a copy that passes every link and image URL through `resolver` before it is placed,
  /// such as to turn `../guide.md#install` into `/guide/#install`.
  @CheckReturnValue
  public Markdown withUrlResolver(UnaryOperator<String> resolver) {
    return with(s -> s.urlResolver = resolver);
  }

  /// Returns a copy that ends each heading below the first level with a link to itself; see
  /// [dev.nthings.tessera.components.Heading#permalink()].
  @CheckReturnValue
  public Markdown withHeadingPermalinks() {
    return withHeadingPermalinks(title -> "Link to " + title);
  }

  /// As [#withHeadingPermalinks()], with the accessible name that `name` gives each link from the
  /// text of its heading.
  @CheckReturnValue
  public Markdown withHeadingPermalinks(UnaryOperator<String> name) {
    return with(s -> s.permalinks = name);
  }

  /// Returns a copy that titles each alert without a title of its own, such as `> [!NOTE]`, with
  /// `titles` instead of the English name of its kind.
  @CheckReturnValue
  public Markdown withAlertTitles(Function<Callout.Kind, String> titles) {
    return with(s -> s.alertTitles = titles);
  }

  /// Returns a copy that names the checkboxes of task lists `done` and `notDone`, for assistive
  /// technology, instead of `Done` and `Not done`.
  @CheckReturnValue
  public Markdown withTaskLabels(String done, String notDone) {
    return with(s -> {
      s.doneLabel = done;
      s.notDoneLabel = notDone;
    });
  }

  /// Returns a copy that starts every heading id with `prefix`, such as `guide-`, so several texts
  /// with the same headings can share a page. A link such as `[Setup](#setup)` to a heading of its
  /// own text follows it, before [#withUrlResolver(UnaryOperator)] sees the URL. Throws
  /// IllegalArgumentException if `prefix` holds anything but ASCII letters, digits, `.`, `_` and
  /// `-`.
  @CheckReturnValue
  public Markdown withHeadingIdPrefix(String prefix) {
    if (!prefix.matches("[A-Za-z0-9._-]*")) {
      throw new IllegalArgumentException(
          "A heading id prefix holds only letters, digits, '.', '_' and '-': " + prefix);
    }
    return with(s -> s.headingIdPrefix = prefix);
  }

  /// Returns a copy that turns straight quotes into curly ones, `--` into an en dash, `---` into an
  /// em dash, and `...` into an ellipsis, in text outside code and bare URLs. Heading ids keep the
  /// plain punctuation, so links to them stay the same.
  @CheckReturnValue
  public Markdown withSmartPunctuation() {
    return with(s -> s.smartPunctuation = true);
  }

  /// Marks parsed content with this project-defined source for editorial diagnostics. The file or
  /// display name passed to parse still supplies the diagnostic coordinates.
  @CheckReturnValue
  public Markdown withOrigin(ContentOrigin origin) {
    Objects.requireNonNull(origin);
    return with(s -> s.origin = origin);
  }

  /// Parses `source` into its front matter and document body, naming it `<markdown>` in
  /// diagnostics. Unreadable front matter throws [MarkdownParseException].
  public MarkdownPage parse(String source) {
    return parse("<markdown>", source);
  }

  /// Reads a UTF-8 file and retains the supplied path for diagnostics.
  public MarkdownPage parse(Path path) throws IOException {
    return parse(path.toString(), Files.readString(path));
  }

  /// Parses in-memory text with a diagnostic source name. Unreadable front matter throws
  /// [MarkdownParseException].
  public MarkdownPage parse(String name, String source) {
    if (name.isBlank()) {
      throw new IllegalArgumentException("Markdown source name cannot be blank");
    }
    // Editors may save a byte order mark, which would hide the first line's syntax.
    var text = source.startsWith("\uFEFF") ? source.substring(1) : source;
    var document = (Document) PARSER.parse(text);
    return new MarkdownPage(
        FrontMatter.of(document, name, settings.origin),
        new MarkdownConverter(settings, name).body(document));
  }

  private static List<Extension> extensions() {
    return List.of(
        YamlFrontMatterExtension.create(RawContentParser::new),
        TablesExtension.create(),
        StrikethroughExtension.create(),
        TaskListItemsExtension.create(),
        AutolinkExtension.create(),
        FootnotesExtension.builder().inlineFootnotes(true).build(),
        AlertsExtension.builder().allowCustomTitles(true).allowNestedAlerts(true).build(),
        ImageAttributesExtension.create());
  }
}
