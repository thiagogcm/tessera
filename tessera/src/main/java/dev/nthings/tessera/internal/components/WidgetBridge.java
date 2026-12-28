package dev.nthings.tessera.internal.components;

import dev.nthings.tessera.components.CodeBlock;
import dev.nthings.tessera.components.ContentTabs;
import dev.nthings.tessera.components.Field;
import dev.nthings.tessera.components.Picture;
import dev.nthings.tessera.components.SearchPalette;
import dev.nthings.tessera.components.Section;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.core.Scope;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.core.ViewContext;
import dev.nthings.tessera.internal.authoring.AuthoringAccess;
import dev.nthings.tessera.internal.authoring.PortableNode;
import dev.nthings.tessera.internal.foundation.Registration;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/// Internal bridge exposing portable component internals to document decorators and the built-in
/// browser widget adapters without creating package cycles or public registration hooks. Each
/// adapter receives its component's host together with a typed model of the parts it drives, bound
/// to [ElementRef]s, so a browser controller never rediscovers structure from class names,
/// attributes or child order.
public abstract class WidgetBridge {
  // Initializing SearchPalette installs the accessor of the components package.
  private static final Registration<WidgetBridge> REGISTERED =
      new Registration<>("Component accessor", SearchPalette::of);

  protected WidgetBridge() {}

  public abstract Scope codeBlock(
      CodeBlock block, TagElement toolbar, boolean separate, ElementRef target);

  /// A field's host, holding its label and hint, the wired control with the scope of a `Select`,
  /// and the error message, which follows the control.
  public record FieldParts(
      TagElement host,
      TagElement control,
      @Nullable Scope controlScope,
      @Nullable TagElement error) {}

  /// Keyed tabs: the host, each tab in order, the selection the host renders, or `null` when no tab
  /// is enabled, and whether arrow keys only move focus.
  public record TabsParts(
      TagElement host, List<TabPart> tabs, @Nullable String selected, boolean manual) {}

  /// One tab: its key, whether it can be selected, and the refs bound to its tab and panel.
  public record TabPart(String key, boolean enabled, ElementRef tab, ElementRef panel) {}

  /// A search palette's dialog, its query input, its no-results status and its results in order.
  public record SearchParts(
      TagElement host, ElementRef input, ElementRef empty, List<SearchResult> results) {}

  /// One result link, bound to `ref`, and what it shows.
  public record SearchResult(ElementRef ref, SearchLink link) {}

  /// What a result shows, compared by value: a result that changes position keeps its identity.
  public record SearchLink(String group, SearchPalette.Item item) {
    /// The accessible name, the same whether the default layout or a slot renders the result.
    public String name() {
      return Stream.of(item.title(), item.description(), item.badge())
          .filter(Objects::nonNull)
          .collect(Collectors.joining(" "));
    }

    /// Match the model even when a custom result omits or decorates a field.
    public String searchText() {
      return group + " " + name();
    }
  }

  public record SectionParts(TagElement section, TagElement body) {}

  /// The parts of `tabs`. Controlled tabs render `selection` instead of their own.
  public abstract TabsParts tabs(
      ContentTabs tabs, ViewContext context, boolean controlled, @Nullable String selection);

  public abstract FieldParts field(Field field);

  public abstract SearchParts search(SearchPalette palette);

  public abstract SectionParts section(Section section);

  /// The viewport range in which `picture` shows its fallback image, as a media query.
  public abstract String fallbackMedia(Picture picture);

  /// The scope of a portable built-in scope such as a dialog, field, tabs or search palette.
  public static Scope scope(IntoElement source) {
    var placement = AuthoringAccess.get().portable(source.intoElement());
    return ((PortableNode.ScopePlacement) placement).scope();
  }

  public static void register(WidgetBridge bridge) {
    REGISTERED.register(bridge);
  }

  public static WidgetBridge get() {
    return REGISTERED.get();
  }
}
