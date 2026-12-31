package dev.nthings.tessera.showcase;

import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.core.Elements.li;
import static dev.nthings.tessera.core.Elements.ul;

import dev.nthings.tessera.components.CodeBlock;
import dev.nthings.tessera.components.Formatting;
import dev.nthings.tessera.components.Section;
import dev.nthings.tessera.core.DocumentContent;
import dev.nthings.tessera.core.ElementBlock;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.css.Border;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.Layout;
import dev.nthings.tessera.css.Tokens;
import dev.nthings.tessera.document.DocumentComponent;
import dev.nthings.tessera.document.DocumentContext;
import dev.nthings.tessera.document.DocumentElement;
import dev.nthings.tessera.document.components.DocumentSection;
import java.util.ArrayList;
import java.util.List;

/// One showcase section: description, platform features, live example and its Java source.
final class Demo implements DocumentComponent {

  private final String id;
  private final String title;
  private final String summary;
  private List<String> features = List.of();
  private final List<DocumentContent> examples = new ArrayList<>();
  private String[] code = {};
  private Section.Surface surface = Section.Surface.CARD;

  private Demo(String id, String title, String summary) {
    this.id = id;
    this.title = title;
    this.summary = summary;
  }

  static Demo of(String id, String title, String summary) {
    return new Demo(id, title, summary);
  }

  Demo features(String... names) {
    this.features = List.of(names);
    return this;
  }

  /// Adds examples, portable or document content such as deferred dialogs or footnotes.
  Demo example(DocumentContent... content) {
    examples.addAll(List.of(content));
    return this;
  }

  Demo code(String... lines) {
    this.code = lines;
    return this;
  }

  Demo surface(Section.Surface kind) {
    this.surface = kind;
    return this;
  }

  /// Card styling shared by panels and popovers.
  static TagElement surface(TagElement box, CssLength radius) {
    return box.rounded(radius)
        .bg(Tokens.SURFACE_CARD)
        .border(Border.hairline(Tokens.BORDER_SUBTLE));
  }

  /// A small card holding a tooltip's text.
  static ElementBlock tooltip(String text) {
    return tip -> surface(tip.p(CssLength.rem(0.5)), CssLength.rem(0.375)).text(text);
  }

  static TagElement tile(String label) {
    return surface(div().p(CssLength.rem(1)).fontWeight(600).text(label), CssLength.rem(0.75));
  }

  String id() {
    return id;
  }

  String title() {
    return title;
  }

  @Override
  public DocumentContent expand(DocumentContext context) {
    var section =
        Section.of(id, title)
            .surface(surface)
            .description(summary)
            .child(
                ul().ariaLabel("Platform features")
                    .listStyleNone()
                    .styles(Layout.cluster(CssLength.rem(0.375)))
                    .children(features.stream().map(name -> li(Formatting.inlineCode(name)))));
    var stage =
        DocumentElement.of(
                div()
                    .styles(Layout.stack(CssLength.rem(1)))
                    .p(CssLength.rem(1.25))
                    .rounded(CssLength.rem(0.75))
                    .bg(Tokens.SURFACE_CANVAS)
                    .border(Border.hairline(Tokens.BORDER_SUBTLE)))
            .children(examples);
    return DocumentSection.of(
        section, stage, CodeBlock.ofLines(code).filename("Usage").language("java"));
  }
}
