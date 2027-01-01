package dev.nthings.tessera.document.components;

import static dev.nthings.tessera.core.Elements.a;
import static dev.nthings.tessera.core.Elements.details;
import static dev.nthings.tessera.core.Elements.li;
import static dev.nthings.tessera.core.Elements.nav;
import static dev.nthings.tessera.core.Elements.ol;
import static dev.nthings.tessera.core.Elements.span;
import static dev.nthings.tessera.core.Elements.summary;

import dev.nthings.tessera.components.ComponentPart;
import dev.nthings.tessera.components.ComponentStyle;
import dev.nthings.tessera.core.Content;
import dev.nthings.tessera.core.OutlineHeading;
import dev.nthings.tessera.core.Scope;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.core.ViewContext;
import dev.nthings.tessera.css.Animatable;
import dev.nthings.tessera.css.Border;
import dev.nthings.tessera.css.CssDuration;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.Cursor;
import dev.nthings.tessera.css.Easing;
import dev.nthings.tessera.css.Media;
import dev.nthings.tessera.css.Overflow;
import dev.nthings.tessera.css.ScopeStyle;
import dev.nthings.tessera.css.SnapAlign;
import dev.nthings.tessera.css.State;
import dev.nthings.tessera.css.Tokens;
import dev.nthings.tessera.css.Tone;
import dev.nthings.tessera.css.Transform;
import dev.nthings.tessera.css.Transition;
import dev.nthings.tessera.document.DocumentContext;
import dev.nthings.tessera.document.Documents;
import dev.nthings.tessera.foundation.FluentBuilder;
import dev.nthings.tessera.internal.components.Icons;
import dev.nthings.tessera.internal.css.Tints;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;
import org.jspecify.annotations.Nullable;

/// Collapsible `<nav>` of links to the page's headings, with the link for the section in view
/// highlighted. Create one with [#of(String)]: it lists every heading collected into the document
/// outline, such as `Section` and `Heading` entries, in collection order, and is resolved after
/// layout, so it may appear before the sections it lists. Headings that do not opt into the
/// outline, including dialog titles and the footnotes heading, are omitted. [#headings(List)] lists
/// a fixed set instead. [DocLayout] places one beside its sections.
public final class TableOfContents extends BuiltinDocumentComponent
    implements FluentBuilder<TableOfContents> {

  /// The disclosure around the summary and list.
  public static final ComponentPart<TableOfContents> DISCLOSURE =
      ComponentPart.of(TableOfContents.class, ":scope .toc-collapsible-wrapper");

  /// The clickable title row.
  public static final ComponentPart<TableOfContents> SUMMARY =
      ComponentPart.of(TableOfContents.class, ":scope .toc-summary");

  /// The disclosure indicator in either state.
  public static final ComponentPart<TableOfContents> CHEVRON =
      ComponentPart.of(TableOfContents.class, ":scope .toc-chevron");

  /// The disclosure indicator while the list is visible.
  public static final ComponentPart<TableOfContents> OPEN_CHEVRON =
      ComponentPart.of(TableOfContents.class, ":scope details:open .toc-chevron");

  /// The ordered list of headings.
  public static final ComponentPart<TableOfContents> LIST =
      ComponentPart.of(TableOfContents.class, ":scope ol");

  /// Every heading link.
  public static final ComponentPart<TableOfContents> LINK =
      ComponentPart.of(TableOfContents.class, ":scope a");

  /// The link the browser marks as the current scroll target.
  public static final ComponentPart<TableOfContents> CURRENT =
      ComponentPart.of(TableOfContents.class, ":scope a:target-current");

  private static final List<ComponentPart<TableOfContents>> LEVEL_LINKS =
      IntStream.rangeClosed(1, 6)
          .mapToObj(level ->
              ComponentPart.of(TableOfContents.class, ":scope a[data-level=\"" + level + "\"]"))
          .toList();

  /// Links to headings of the given level. Throws IllegalArgumentException outside 1 through 6.
  public static ComponentPart<TableOfContents> linkAtLevel(int level) {
    if (level < 1 || level > 6) {
      throw new IllegalArgumentException("Heading level must be between 1 and 6");
    }
    return LEVEL_LINKS.get(level - 1);
  }

  private final String title;
  private String label;
  private final List<ComponentStyle.Block<TableOfContents>> refinements = new ArrayList<>(0);
  private boolean collapsed;
  private @Nullable String id;
  private @Nullable List<OutlineHeading> headings;
  private int minLevel = 1;
  private int maxLevel = 6;

  private TableOfContents(String title) {
    this.title = title;
    this.label = title;
  }

  /// Creates a table of contents titled `title`, which is its visible heading and default landmark
  /// name.
  public static TableOfContents of(String title) {
    return new TableOfContents(title);
  }

  @Override
  public TableOfContents self() {
    return this;
  }

  /// Sets the navigation landmark name without changing the visible disclosure title. Use distinct
  /// names for multiple outlines on the same page.
  public TableOfContents label(String label) {
    this.label = label;
    return this;
  }

  /// Names this instance in the enclosing id scope. Without it, the compiler assigns
  /// `table-of-contents-<n>`.
  public TableOfContents scopeId(String id) {
    this.id = id;
    return this;
  }

  /// Starts with the native disclosure closed. By default the headings are visible.
  public TableOfContents initiallyCollapsed() {
    collapsed = true;
    return this;
  }

  /// Refines the navigation scope after its built-in rules, in call order. The rules apply to both
  /// explicit headings and the outline collected during document expansion.
  public TableOfContents scopeStyles(ComponentStyle.Block<TableOfContents> styles) {
    refinements.add(styles);
    return this;
  }

  /// Lists `headings`, in order, instead of the headings registered on the page.
  public TableOfContents headings(List<OutlineHeading> headings) {
    this.headings = List.copyOf(headings);
    return this;
  }

  /// Limits rendered entries to headings with levels between `min` and `max`, inclusive. Throws
  /// IllegalArgumentException unless `1 <= min <= max <= 6`. Applies to both collected outline
  /// headings and explicit [#headings(List)] entries. Defaults to `1` through `6`.
  public TableOfContents levels(int min, int max) {
    if (min < 1 || max > 6 || min > max) {
      throw new IllegalArgumentException(
          "Heading level range must satisfy 1 <= min <= max <= 6: [" + min + ", " + max + "]");
    }
    this.minLevel = min;
    this.maxLevel = max;
    return this;
  }

  @Override
  Content expand(DocumentContext context) {
    var fixed = headings;
    return fixed != null ? links(fixed) : Documents.late(late -> links(late.headings()));
  }

  private Links links(List<OutlineHeading> headings) {
    var listed =
        headings.stream()
            .filter(heading -> heading.level() >= minLevel && heading.level() <= maxLevel)
            .toList();
    return new Links(title, label, id, listed, collapsed, List.copyOf(refinements));
  }

  /// The rendered list, a scope for its scoped styles.
  private record Links(
      String title,
      String label,
      @Nullable String scopeId,
      List<OutlineHeading> items,
      boolean collapsed,
      List<ComponentStyle.Block<TableOfContents>> refinements)
      implements Scope {

    @Override
    public String scopeName() {
      return "table-of-contents";
    }

    @Override
    public void configureScope(ScopeStyle scope) {
      var styles = ComponentStyle.of(TableOfContents.class, scope);
      styles
          .part(
              SUMMARY,
              s ->
                  s.flex()
                      .itemsCenter()
                      .justifyBetween()
                      .py(CssLength.rem(0.35))
                      .px(Tokens.SPACE_1)
                      .listStyleNone()
                      .cursor(Cursor.POINTER)
                      .textColor(Tokens.TEXT_MUTED)
                      .fontSize(Tokens.FONT_SIZE_XS)
                      .fontWeight(700)
                      .on(State.HOVER, h -> h.textColor(Tokens.TEXT_PRIMARY)))
          .part(OPEN_CHEVRON, s -> s.transform(Transform.rotate(90)))
          .on(
              Media.MOTION_SAFE,
              m ->
                  m.part(
                          CHEVRON,
                          s ->
                              s.transition(
                                  Transition.of(
                                      CssDuration.ms(200), Easing.ease(), Animatable.TRANSFORM)))
                      .select(
                          ":scope details::details-content",
                          s ->
                              s.blockSize(CssLength.px(0))
                                  .overflow(Overflow.CLIP)
                                  .transition(Transition.disclosure()))
                      .select(
                          ":scope details:open::details-content",
                          s -> s.blockSize(CssLength.auto())))
          .part(
              DISCLOSURE,
              s ->
                  s.scrollTargetGroupAuto()
                      .borderInlineStart(Border.hairline(Tokens.BORDER_SUBTLE))
                      .ps(Tokens.SPACE_1))
          .part(LIST, s -> s.listStyleNone().flex().flexCol().gap(Tokens.SPACE_0_5))
          .part(
              LINK,
              s ->
                  s.block()
                      .py(CssLength.rem(0.35))
                      .px(Tokens.SPACE_3)
                      .textColor(Tokens.TEXT_MUTED)
                      .fontSize(Tokens.FONT_SIZE_SM)
                      .rounded(Tokens.RADIUS_SM)
                      .textDecorationNone()
                      .transition(
                          Transition.controlFeedback()
                              .properties(Animatable.COLOR, Animatable.BACKGROUND))
                      .on(
                          State.HOVER,
                          h -> h.textColor(Tokens.TEXT_PRIMARY).bg(Tokens.SURFACE_SUBTLE)))
          .part(linkAtLevel(3), s -> s.ps(Tokens.SPACE_6).fontSize(Tokens.FONT_SIZE_XS))
          .part(linkAtLevel(4), s -> s.ps(Tokens.SPACE_8).fontSize(Tokens.FONT_SIZE_XS))
          .part(linkAtLevel(5), s -> s.ps(Tokens.SPACE_10).fontSize(Tokens.FONT_SIZE_XS))
          .part(linkAtLevel(6), s -> s.ps(Tokens.SPACE_12).fontSize(Tokens.FONT_SIZE_XS))
          .part(
              CURRENT,
              s ->
                  s.textColor(Tints.CURRENT_ENTRY.text(Tone.ACCENT))
                      .fontWeight(600)
                      .borderInlineStart(Border.solid(CssLength.px(3), Tokens.ACCENT_PRIMARY))
                      .bg(Tints.CURRENT_ENTRY.fill(Tone.ACCENT))
                      .scrollSnapAlign(SnapAlign.CENTER));
      refinements.forEach(styles::styles);
    }

    @Override
    public TagElement expand(ViewContext context) {
      var list = ol();
      for (var item : items) {
        list.child(
            li().child(
                    a(item.target())
                        .attr("data-level", Integer.toString(item.level()))
                        .text(item.title())));
      }

      var summaryEl =
          summary()
              .attr("class", "toc-summary")
              .child(span().text(title))
              .child(Icons.chevronRight(14).attr("class", "toc-chevron"));

      var detailsEl =
          details()
              .onlyIf(!collapsed, el -> el.boolAttr("open"))
              .attr("class", "toc-collapsible-wrapper")
              .child(summaryEl)
              .child(list);

      return nav().ariaLabel(label).child(detailsEl);
    }
  }
}
