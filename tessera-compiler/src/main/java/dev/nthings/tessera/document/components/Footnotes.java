package dev.nthings.tessera.document.components;

import dev.nthings.tessera.core.Content;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.Role;
import dev.nthings.tessera.core.StateKey;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.css.Border;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.ScopeStyle;
import dev.nthings.tessera.css.Tokens;
import dev.nthings.tessera.css.Tone;
import dev.nthings.tessera.document.DocumentContext;
import dev.nthings.tessera.document.DocumentScope;
import dev.nthings.tessera.document.Documents;
import dev.nthings.tessera.foundation.FluentBuilder;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntFunction;
import org.jspecify.annotations.Nullable;

/// Endnotes list for the page's [Footnote] definitions. Each note appears once and links back to
/// every reference. Create one with [#of()] to place the list; without one, the list is appended at
/// the end of the document. The list is filled after layout, so it may precede the references and
/// still cover every one. Its heading is an `<h2>` and is not a document-outline heading.
/// [#referenceLabels] and [#backlinkLabels] set the names of the links in both directions. A second
/// list on the page repeats every note and reports `duplicate-id`.
public final class Footnotes extends BuiltinDocumentComponent implements FluentBuilder<Footnotes> {

  /// One definition on the page, numbered by its first reference, with a marker for each
  /// occurrence.
  record Entry(int number, ElementRef note, Content body, List<ElementRef> markers) {}

  /// The page's definitions, in the order of their first references.
  private static final class Registry {
    private final Map<Footnote, Entry> entries = new LinkedHashMap<>();
    private boolean sectionPlaced;
    private IntFunction<String> referenceLabels = number -> "Footnote " + number;
  }

  private static final StateKey<Registry> REGISTRY =
      StateKey.of("footnotes", Registry.class, Registry::new);

  /// Names the link back to one occurrence of a reference to a note.
  @FunctionalInterface
  public interface BacklinkLabel {
    /// The accessible name for the reference `number`. `occurrence` counts from 1.
    String of(int number, int occurrence);
  }

  private String title = "Footnotes";
  private @Nullable IntFunction<String> referenceLabels;
  private BacklinkLabel backlinkLabels =
      (number, occurrence) ->
          "Back to reference " + number + (occurrence == 1 ? "" : ", occurrence " + occurrence);

  private Footnotes() {}

  /// Creates an endnotes list titled "Footnotes". Use one per page.
  public static Footnotes of() {
    return new Footnotes();
  }

  @Override
  public Footnotes self() {
    return this;
  }

  /// Sets the visible heading, which also names the list. The default is `Footnotes`.
  public Footnotes title(String title) {
    this.title = title;
    return this;
  }

  /// Sets the accessible name of every reference on the page by the number of its note, such as
  /// `number -> "Nota " + number`. The default is `Footnote 1` for the first note.
  public Footnotes referenceLabels(IntFunction<String> labels) {
    this.referenceLabels = labels;
    return this;
  }

  /// Sets the accessible names of the links back to the references. The defaults are `Back to
  /// reference 1` and, for a repeated reference, `Back to reference 1, occurrence 2`.
  public Footnotes backlinkLabels(BacklinkLabel labels) {
    this.backlinkLabels = labels;
    return this;
  }

  /// The accessible name of a reference to the note `number`, known once the body is expanded.
  static String referenceLabel(DocumentContext context, int number) {
    return context.state(REGISTRY).referenceLabels.apply(number);
  }

  /// Records one reference to `note`, whose marker is the entry's last. The first reference assigns
  /// the note's number and endnote id. Without an explicit list, endnotes are appended after all
  /// content.
  static Entry reference(DocumentContext context, Footnote note) {
    var registry = context.state(REGISTRY);
    var entry = registry.entries.get(note);
    if (entry == null) {
      var number = registry.entries.size() + 1;
      var id = note.id();
      var target = ElementRef.scoped("fn-" + (id != null ? id : Integer.toString(number)));
      entry = new Entry(number, target, note.body(), new ArrayList<>());
      registry.entries.put(note, entry);
    }
    entry.markers().add(ElementRef.anonymous());
    context.atDocumentEnd(
        REGISTRY, _ -> registry.sectionPlaced ? Elements.empty() : new Footnotes());
    return entry;
  }

  @Override
  Content expand(DocumentContext context) {
    var registry = context.state(REGISTRY);
    registry.sectionPlaced = true;
    if (referenceLabels != null) {
      registry.referenceLabels = referenceLabels;
    }
    var heading = title;
    var labels = backlinkLabels;
    return Documents.late(_ ->
        registry.entries.isEmpty()
            ? Elements.empty()
            : new EndnotesView(heading, labels, registry.entries.values()));
  }

  /// The endnotes list, a scope for its scoped styles. `entries` grows while it expands, because a
  /// note body may refer to further notes.
  private record EndnotesView(String title, BacklinkLabel labels, Collection<Entry> entries)
      implements DocumentScope {

    @Override
    public String scopeId() {
      return "footnotes";
    }

    @Override
    public String scopeName() {
      return "footnotes-section";
    }

    @Override
    public void configureScope(ScopeStyle scope) {
      scope
          .root(s ->
              s.mt(Tokens.SPACE_10)
                  .pt(Tokens.SPACE_5)
                  .borderBlockStart(Border.hairline(Tokens.BORDER_SUBTLE))
                  .fontSize(Tokens.FONT_SIZE_SM)
                  .textColor(Tokens.TEXT_MUTED))
          .select(":scope ol", s -> s.flex().flexCol().gap(Tokens.SPACE_2).ps(Tokens.SPACE_6))
          .select(
              ":scope li:target",
              s ->
                  s.highlight(Tone.ACCENT)
                      .px(Tokens.SPACE_2)
                      .py(Tokens.SPACE_1)
                      .textColor(Tokens.TEXT_PRIMARY));
    }

    @Override
    public TagElement expand(DocumentContext context) {
      var heading = ElementRef.scoped("heading");
      return Elements.section()
          .role(Role.DOC_ENDNOTES)
          .ariaLabelledBy(heading)
          .children(
              Elements.h2()
                  .id(heading)
                  .fontSize(Tokens.FONT_SIZE_MD)
                  .textColor(Tokens.TEXT_PRIMARY)
                  .py(Tokens.SPACE_2)
                  .text(title),
              Elements.ol().tabularNums().child(notes(0)));
    }

    /// The notes from index `from` on, then the notes that only their bodies refer to.
    private Content notes(int from) {
      var batch = entries.stream().skip(from).toList();
      return batch.isEmpty()
          ? Elements.empty()
          : Elements.fragment(
              Elements.fragment(batch.stream().map(this::note)),
              Documents.late(_ -> notes(from + batch.size())));
    }

    /// The backlinks are resolved after the note bodies, which may refer to other notes.
    private Content note(Entry entry) {
      return Elements.li()
          .id(entry.note())
          .scrollMarginBlockStart(CssLength.rem(7))
          .child(entry.body())
          .child(Documents.late(_ -> backlinks(entry)));
    }

    private Content backlinks(Entry entry) {
      var links = Elements.fragment();
      var occurrence = 1;
      for (var marker : entry.markers()) {
        links
            .text(" ")
            .child(
                Elements.a(marker)
                    .role(Role.DOC_BACKLINK)
                    .ariaLabel(labels.of(entry.number(), occurrence))
                    .textColor(Tokens.ACCENT_TEXT)
                    .px(Tokens.SPACE_1)
                    .text("↩"));
        occurrence++;
      }
      return links;
    }
  }
}
