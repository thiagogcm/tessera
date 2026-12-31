package dev.nthings.tessera.components;

import dev.nthings.tessera.core.Content;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.HtmlTag;
import dev.nthings.tessera.core.OutlineHeading;
import dev.nthings.tessera.core.ParentElement;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.core.ViewContext;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.Group;
import dev.nthings.tessera.css.State;
import dev.nthings.tessera.css.StyleBlock;
import dev.nthings.tessera.css.Styled;
import dev.nthings.tessera.css.Tokens;
import dev.nthings.tessera.foundation.FluentBuilder;
import dev.nthings.tessera.internal.authoring.AuthoringAccess;
import dev.nthings.tessera.internal.components.Icons;
import org.jspecify.annotations.Nullable;

/// Native HTML heading, `h1` through `h6`, with phrasing content and an optional document-outline
/// entry. Create one with [#of(int, String)] when the visible text and the navigation label are the
/// same plain string, or [#of(int, String, Content...)] when the visible title is rich and the
/// table of contents needs a separate plain label. Levels outside 1 through 6 throw
/// IllegalArgumentException. This primitive does not represent heading levels above 6.
///
/// The heading does not register itself. Call [#outline(ElementRef)] to put `label` in the document
/// outline, aimed at `target`. Dialog titles, footnote chrome, and other interface headings leave
/// the outline unset. [#id(ElementRef)] binds an anchor on the heading element itself; a section
/// can aim the outline at the section instead. [#permalink()] adds a link to that anchor, shown
/// while the heading is hovered or the link has focus.
public final class Heading extends BuiltinComponent
    implements Styled<Heading>, ParentElement<Heading>, FluentBuilder<Heading> {

  private final int level;
  private final String label;
  private final TagElement heading;
  private @Nullable ElementRef anchor;

  /// The accessible name of the permalink, or `null` without one.
  private @Nullable String permalink;

  private static final Group PERMALINK = Group.named("heading-permalink");

  private Heading(int level, String label) {
    this.level = level;
    this.label = label;
    this.heading = Elements.el(HtmlTag.heading(level));
  }

  /// A level-`level` heading whose visible text and navigation label are both `text`.
  public static Heading of(int level, String text) {
    return new Heading(level, text).text(text);
  }

  /// A level-`level` heading. `label` is the plain navigation label. `content` is the visible
  /// phrasing and is not copied into the outline.
  public static Heading of(int level, String label, Content... content) {
    return new Heading(level, label).children(content);
  }

  /// Binds `anchor` on the heading element.
  public Heading id(ElementRef anchor) {
    this.anchor = anchor;
    return this;
  }

  /// Includes this heading in the document outline, linking to the element bound to `target`. The
  /// outline uses [#of]'s plain label and this heading's level. Bind `target` on the page.
  public Heading outline(ElementRef target) {
    AuthoringAccess.get().tag(heading).navigationHeading = new OutlineHeading(target, label, level);
    return this;
  }

  /// Ends the heading with a link to its own [#id(ElementRef)] anchor, named `Link to <label>`, so
  /// readers can copy the section's URL. It is shown while the heading is hovered or the link has
  /// focus. A heading without an anchor reports `heading-permalink`.
  public Heading permalink() {
    return permalink("Link to " + label);
  }

  /// As [#permalink()], with `name` as the accessible name of the link.
  public Heading permalink(String name) {
    this.permalink = name;
    return this;
  }

  /// Applies declarations to the heading element, in call order. It has no styles of its own.
  @Override
  public Heading styles(StyleBlock block) {
    heading.styles(block);
    return this;
  }

  /// The type scale of headings in document content, shared by [Section] titles and [Prose].
  static StyleBlock scale(int level) {
    return switch (level) {
      case 1 -> s -> s.fontSize(CssLength.rem(2)).fontWeight(700);
      case 2 -> s -> s.fontSize(Tokens.FONT_SIZE_2XL).fontWeight(700);
      case 3 -> s -> s.fontSize(Tokens.FONT_SIZE_XL).fontWeight(600);
      case 4 -> s -> s.fontSize(Tokens.FONT_SIZE_LG).fontWeight(600);
      case 5 -> s -> s.fontSize(Tokens.FONT_SIZE_MD).fontWeight(600);
      case 6 -> s -> s.fontSize(Tokens.FONT_SIZE_SM).fontWeight(700);
      default -> throw new IllegalArgumentException("Heading level must be 1 to 6: " + level);
    };
  }

  @Override
  public Heading self() {
    return this;
  }

  @Override
  public Heading child(Content child) {
    heading.child(child);
    return this;
  }

  @Override
  Content expand(ViewContext context) {
    var tag = heading.toTagElement();
    if (anchor != null) {
      tag.id(anchor);
    }
    if (permalink != null) {
      if (anchor == null) {
        context.report(
            "heading-permalink",
            "Heading '" + label + "' has a permalink but no anchor",
            "Bind the heading with id(ElementRef) so the permalink has a target.");
      } else {
        tag.group(PERMALINK)
            .child(
                Elements.a(anchor, Icons.link(16))
                    .ariaLabel(permalink)
                    .ms(Tokens.SPACE_2)
                    .inlineFlex()
                    .textColor(Tokens.TEXT_MUTED)
                    .opacity(0)
                    .on(PERMALINK.state(State.HOVER), s -> s.opacity(1))
                    .on(State.FOCUS_VISIBLE, s -> s.opacity(1))
                    .on(State.HOVER, s -> s.textColor(Tokens.ACCENT_TEXT)));
      }
    }
    return tag;
  }
}
