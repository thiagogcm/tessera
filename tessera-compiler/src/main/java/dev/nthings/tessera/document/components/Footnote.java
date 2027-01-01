package dev.nthings.tessera.document.components;

import dev.nthings.tessera.core.Content;
import dev.nthings.tessera.core.Element;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.Role;
import dev.nthings.tessera.css.Border;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.Tokens;
import dev.nthings.tessera.document.DocumentComponent;
import dev.nthings.tessera.document.DocumentContext;
import dev.nthings.tessera.document.Documents;
import dev.nthings.tessera.foundation.FluentBuilder;
import org.jspecify.annotations.Nullable;

/// One footnote definition: its body, an optional identity, and an optional preview. Place
/// [#reference()] at each occurrence. The first occurrence on the page assigns the note's number;
/// later occurrences reuse it and add their own backlink. The body is expanded once, in the
/// [Footnotes] list. A plain-text note previews that text, because the preview is new text and not
/// a second copy of an element. A markup body is not copied into the preview; supply
/// [#preview(String)] or [#preview(Content)] when a hover preview is wanted. A preview element is
/// placed at every reference, so keep element ids out of a preview that is reused.
///
/// Set [#id(String)] before the note is referenced. It names the endnote in the footnotes scope
/// (`fn-<id>`). Without it, the number is used. Reusing an id for two definitions reports
/// `duplicate-id`. [Footnotes#referenceLabels] names the references. This registry is a document
/// contribution, not a portable component.
public final class Footnote implements FluentBuilder<Footnote> {

  private final Content body;
  private @Nullable String id;
  private @Nullable Element preview;

  private Footnote(Content body) {
    this.body = body;
  }

  /// A note whose body is the plain text `text`. Each reference previews that text.
  public static Footnote of(String text) {
    return new Footnote(Elements.text(text)).preview(text);
  }

  /// A note whose body is `body`. The body is placed only in the endnote. There is no preview until
  /// [#preview(String)] or [#preview(Content)].
  public static Footnote of(Content body) {
    return new Footnote(body.intoElement());
  }

  @Override
  public Footnote self() {
    return this;
  }

  /// Names the endnote `fn-<id>` inside the footnotes scope. Characters outside `[A-Za-z0-9_-]`
  /// become `-`.
  public Footnote id(String id) {
    this.id = id;
    return this;
  }

  /// Shows `text` in each reference's hover preview instead of the default plain-text preview.
  public Footnote preview(String text) {
    return preview(Elements.text(text));
  }

  /// Shows `preview` in each reference's hover preview. The note body is not used as the preview.
  /// The same preview element is placed at every reference.
  public Footnote preview(Content preview) {
    this.preview = preview.intoElement();
    return this;
  }

  /// A reference to this note. Each call is a separate occurrence with its own marker and backlink.
  /// Numbering and the endnote list are document assembly, so the reference is document content:
  /// place it in the text of a page, such as a paragraph.
  public Content reference() {
    return new FootnoteReference(this);
  }

  @Nullable String id() {
    return id;
  }

  Content body() {
    return body;
  }

  /// The preview each reference places, or `null` when this note has none.
  @Nullable Element preview() {
    return preview;
  }

  /// One reference occurrence. The compiler assigns its marker an id in the enclosing scope.
  private record FootnoteReference(Footnote note) implements DocumentComponent {

    @Override
    public Content expand(DocumentContext context) {
      var entry = Footnotes.reference(context, note);
      return Elements.sup()
          .id(entry.markers().getLast())
          .scrollMarginBlockStart(CssLength.rem(7))
          // The list that names the references can follow them.
          .child(Documents.late(late -> link(late, entry)));
    }

    private Content link(DocumentContext context, Footnotes.Entry entry) {
      var link =
          Elements.a(entry.note())
              .role(Role.DOC_NOTEREF)
              .ariaLabel(Footnotes.referenceLabel(context, entry.number()))
              .textColor(Tokens.ACCENT_TEXT)
              .fontWeight(600)
              .text("[" + entry.number() + "]");
      var preview = note.preview();
      if (preview != null) {
        link.tooltip(tip ->
            tip.p(Tokens.SPACE_3)
                .maxInlineSize(CssLength.rem(22))
                .bg(Tokens.SURFACE_CARD)
                .border(Border.hairline(Tokens.BORDER_SUBTLE))
                .rounded(Tokens.RADIUS_LG)
                .child(preview));
      }
      return link;
    }
  }
}
