package dev.nthings.tessera.components;

import static dev.nthings.tessera.core.Elements.a;
import static dev.nthings.tessera.core.Elements.button;
import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.core.Elements.footer;
import static dev.nthings.tessera.core.Elements.input;
import static dev.nthings.tessera.core.Elements.span;

import com.google.errorprone.annotations.CheckReturnValue;
import dev.nthings.tessera.core.BuiltinCommand;
import dev.nthings.tessera.core.ClosedBy;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.InputType;
import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.core.Role;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.core.ViewContext;
import dev.nthings.tessera.css.Border;
import dev.nthings.tessera.css.CssColor;
import dev.nthings.tessera.css.CssContent;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.Cursor;
import dev.nthings.tessera.css.Overflow;
import dev.nthings.tessera.css.ScopeStyle;
import dev.nthings.tessera.css.State;
import dev.nthings.tessera.css.Tokens;
import dev.nthings.tessera.css.Tone;
import dev.nthings.tessera.css.Transform;
import dev.nthings.tessera.internal.authoring.AuthoringAccess;
import dev.nthings.tessera.internal.authoring.BundledBehavior;
import dev.nthings.tessera.internal.components.Icons;
import dev.nthings.tessera.internal.components.WidgetBridge;
import dev.nthings.tessera.internal.components.WidgetBridge.SearchLink;
import dev.nthings.tessera.internal.components.WidgetBridge.SearchParts;
import dev.nthings.tessera.internal.components.WidgetBridge.SearchResult;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/// Quick-open search dialog over the links you add with [#item]. Create one with [#of()], place its
/// [#triggerButton()] where users open it, and place the palette itself, usually with
/// `Documents.deferred`. A static document loads the palette's script once, shared by every palette
/// on the page; without it, the dialog opens and closes and lists every link unfiltered.
///
/// The dialog, input, no-results status and result ids are prefixed with its [#scopeId(String)], as
/// in `<id>--dialog`, `<id>--input`, `<id>--empty` and `<id>--result-<n>`, numbering results from 1
/// in order. Without a scope id, the compiler numbers instances `search-palette-<n>`.
public final class SearchPalette extends CustomizableScope<SearchPalette> {

  /// Header of this SearchPalette.
  public static final ComponentPart<SearchPalette> HEADER =
      new ComponentPart<>(":scope .palette-header");

  /// Input of this SearchPalette.
  public static final ComponentPart<SearchPalette> INPUT =
      new ComponentPart<>(":scope .palette-input");

  /// Results of this SearchPalette.
  public static final ComponentPart<SearchPalette> RESULTS =
      new ComponentPart<>(":scope .palette-results");

  /// Group of this SearchPalette.
  public static final ComponentPart<SearchPalette> GROUP =
      new ComponentPart<>(":scope .palette-group");

  /// Group title of this SearchPalette.
  public static final ComponentPart<SearchPalette> GROUP_TITLE =
      new ComponentPart<>(":scope .palette-group-title");

  /// Empty of this SearchPalette.
  public static final ComponentPart<SearchPalette> EMPTY =
      new ComponentPart<>(":scope .palette-empty");

  /// Footer of this SearchPalette.
  public static final ComponentPart<SearchPalette> FOOTER =
      new ComponentPart<>(":scope .palette-footer");

  /// Every result link, whether authored or fetched.
  public static final ComponentPart<SearchPalette> RESULT =
      new ComponentPart<>(":scope .palette-item");

  /// Links added with [#item(String, Item)], including links with custom [#resultContent].
  public static final ComponentPart<SearchPalette> AUTHORED_RESULT =
      new ComponentPart<>(RESULT.selector() + ":where([data-search-source=authored])");

  /// Links rendered from the document's fetched [#index(String)]. These never invoke the Java slot.
  public static final ComponentPart<SearchPalette> INDEXED_RESULT =
      new ComponentPart<>(RESULT.selector() + ":where([data-search-source=indexed])");

  /// Result title of this SearchPalette.
  public static final ComponentPart<SearchPalette> RESULT_TITLE =
      new ComponentPart<>(":scope .palette-item-title");

  /// Description of this SearchPalette.
  public static final ComponentPart<SearchPalette> DESCRIPTION =
      new ComponentPart<>(":scope .palette-item-desc");

  /// Close of this SearchPalette.
  public static final ComponentPart<SearchPalette> CLOSE =
      new ComponentPart<>(":scope .palette-header > button[command=close]");

  /// An authored search result with its containing group.
  public record Result(String group, Item item) {}

  private @Nullable Slot<Result> resultSlot;
  private @Nullable Slot<String> triggerSlot;
  private @Nullable Slot<String> emptySlot;
  private @Nullable IntoElement footerContent;

  /// Replaces the inside of each authored result link. The title, description and badge remain its
  /// accessible name, including those the slot omits. Results fetched from an index use the browser
  /// renderer and can be styled via [#RESULT].
  public SearchPalette resultContent(Slot<Result> slot) {
    resultSlot = slot;
    return this;
  }

  /// Replaces the icon, label and hints of [#triggerButton()]. Configure before creating triggers.
  public SearchPalette triggerContent(Slot<String> slot) {
    triggerSlot = slot;
    return this;
  }

  /// Replaces the default no-match message inside the live status region.
  public SearchPalette emptyContent(Slot<String> slot) {
    emptySlot = slot;
    return this;
  }

  /// Replaces the keyboard hints at the bottom of the palette.
  public SearchPalette footerContent(IntoElement content) {
    footerContent = content;
    return this;
  }

  static {
    WidgetBridge.register(new WidgetInternals());
  }

  /// One link of a [SearchPalette], added with [SearchPalette#item(String, Item)]. The value is
  /// immutable: [#withDescription(String)] and [#withBadge(String)] return a new one.
  @CheckReturnValue
  public record Item(
      String href, String title, @Nullable String description, @Nullable String badge) {

    /// A link to `href`, titled `title`.
    public static Item of(String href, String title) {
      return new Item(href, title, null, null);
    }

    /// The same link with a secondary `description` line under its title.
    public Item withDescription(String description) {
      return new Item(href, title, description, badge);
    }

    /// The same link with `badge`, such as `New`, shown at its end instead of the arrow.
    public Item withBadge(String badge) {
      return new Item(href, title, description, badge);
    }
  }

  /// A key chord that opens the palette from anywhere on a static page.
  public enum Shortcut {
    /// Control+K, or Command+K on Apple platforms. The trigger's hint shows `Ctrl K`, which the
    /// palette's script turns into `⌘ K` on Apple platforms.
    MOD_K("Control+K Meta+K", "Ctrl", "K"),
    /// Alt+K, or Option+K on Apple platforms. The trigger also gets `accesskey="k"`, so the browser
    /// opens the palette on its own access-key chord when the script is absent.
    ALT_K("Alt+K", "Alt", "K"),
    /// The `/` key, ignored while focus is in a text field or editable region.
    SLASH("/", "/");

    private final String aria;
    private final List<String> keys;

    Shortcut(String aria, String... keys) {
      this.aria = aria;
      this.keys = List.of(keys);
    }
  }

  /// Relative importance of each field. Zero excludes a field from matching.
  public record Ranking(int title, int keywords, int description, int body) {
    public static final Ranking DEFAULT = new Ranking(8, 4, 2, 1);

    public Ranking {
      if (title < 0
          || keywords < 0
          || description < 0
          || body < 0
          || (title == 0 && keywords == 0 && description == 0 && body == 0)) {
        throw new IllegalArgumentException(
            "Search weights must be nonnegative with at least one positive weight");
      }
    }
  }

  private @Nullable String indexUrl;
  private Ranking ranking = Ranking.DEFAULT;

  /// On static pages, search a generated site index on demand. Authored items remain available
  /// while the query is empty or the index is unavailable.
  public SearchPalette index(String url) {
    if (url.isBlank()) {
      throw new IllegalArgumentException("Search index URL cannot be blank");
    }
    indexUrl = url;
    return this;
  }

  /// Sets the field weights for indexed search.
  public SearchPalette ranking(Ranking weights) {
    ranking = weights;
    return this;
  }

  private final ElementRef dialog = ElementRef.scoped("dialog");
  private List<Shortcut> shortcuts = List.of(Shortcut.MOD_K, Shortcut.SLASH);
  private String placeholder = "Search documentation, routes, and sections...";
  private String triggerLabel = "Search docs...";
  private final Map<String, List<Item>> groupedItems = new LinkedHashMap<>();

  private SearchPalette() {}

  /// Creates an empty palette.
  public static SearchPalette of() {
    return new SearchPalette();
  }

  /// Sets the search field's placeholder text.
  public SearchPalette placeholder(String placeholder) {
    this.placeholder = placeholder;
    return this;
  }

  /// Sets the visible text of the [#triggerButton()]. The default is `Search docs...`.
  public SearchPalette triggerLabel(String label) {
    this.triggerLabel = label;
    return this;
  }

  /// Sets the chords that open the palette, replacing the default of [Shortcut#MOD_K] and
  /// [Shortcut#SLASH]. The trigger's hint shows the first one; with none, the trigger has no hint
  /// and only a click opens the palette.
  public SearchPalette shortcuts(Shortcut... shortcuts) {
    this.shortcuts = List.of(shortcuts).stream().distinct().toList();
    return this;
  }

  /// Adds a link to `href`, titled `title`, under `group`. Groups appear in the order they are
  /// first used, and links keep their insertion order.
  public SearchPalette item(String group, String href, String title) {
    return item(group, Item.of(href, title));
  }

  /// Adds `item` under `group`, for a link with a description or a badge: `item("Guides",
  /// SearchPalette.Item.of("/install", "Install").withDescription("Set up"))`.
  public SearchPalette item(String group, Item item) {
    groupedItems.computeIfAbsent(group, _ -> new ArrayList<>()).add(item);
    return this;
  }

  /// A search icon that opens the palette, named by the trigger label, for a bar too narrow for
  /// [#triggerButton()]. It advertises the same shortcuts without showing a key hint.
  public TagElement triggerIcon() {
    return withShortcuts(
        Button.icon(triggerLabel, Icons.search())
            .onlyIf(!styled(), Button::unstyled)
            .command(dialog, BuiltinCommand.SHOW_MODAL)
            .toTagElement());
  }

  /// Creates a button that opens the palette with `command="show-modal"`, showing the trigger label
  /// and a hint for the first of its [#shortcuts(Shortcut...)]. The button's `aria-keyshortcuts`
  /// lists every shortcut, and in a static document the palette's script opens the first palette
  /// whose trigger advertises the chord pressed. Returns a plain [TagElement].
  public TagElement triggerButton() {
    if (triggerSlot != null || !styled()) {
      var trigger =
          triggerSlot == null
              ? Button.of(triggerLabel)
              : Button.of(triggerLabel, triggerSlot.render(triggerLabel));
      return withShortcuts(
          trigger
              .tone(Tone.NEUTRAL)
              .variant(Variant.OUTLINE)
              .onlyIf(!styled(), Button::unstyled)
              .command(dialog, BuiltinCommand.SHOW_MODAL)
              .toTagElement());
    }
    var content = new ArrayList<IntoElement>();
    content.add(Icons.search());
    content.add(span().text(triggerLabel));
    if (!shortcuts.isEmpty()) {
      var first = shortcuts.getFirst();
      var hint = div().flex().itemsCenter().gap(CssLength.rem(0.2)).ms(CssLength.auto());
      for (var key : first.keys) {
        hint.child(
            Formatting.keybinding(key)
                .onlyIf(
                    first == Shortcut.MOD_K && key.equals("Ctrl"),
                    cap -> cap.boolAttr("data-mod-key")));
      }
      content.add(hint.ariaHidden(true));
    }
    return withShortcuts(
        Button.showing(content.toArray(IntoElement[]::new))
            .tone(Tone.NEUTRAL)
            .variant(Variant.OUTLINE)
            .command(dialog, BuiltinCommand.SHOW_MODAL)
            .toTagElement()
            .justifyStart()
            .bg(Tokens.SURFACE_CARD)
            .textColor(Tokens.TEXT_MUTED)
            .fontWeight(400));
  }

  private TagElement withShortcuts(TagElement trigger) {
    return trigger
        .onlyIf(
            !shortcuts.isEmpty(),
            button ->
                button.ariaKeyShortcuts(
                    shortcuts.stream()
                        .map(shortcut -> shortcut.aria)
                        .collect(Collectors.joining(" "))))
        .onlyIf(shortcuts.contains(Shortcut.ALT_K), button -> button.attr("accesskey", "k"));
  }

  @Override
  public SearchPalette self() {
    return this;
  }

  @Override
  TagElement expand(ViewContext context) {
    var host = parts().host();
    if (indexUrl != null) {
      host.attr("data-search-index", indexUrl)
          .attr(
              "data-search-weights",
              "%d %d %d %d"
                  .formatted(
                      ranking.title(), ranking.keywords(), ranking.description(), ranking.body()));
    }
    // Portable expansion marks the host `is="tessera-search"` so static pages load its script.
    AuthoringAccess.get().tag(host).behavior = BundledBehavior.SEARCH;
    return host;
  }

  SearchParts parts() {
    var input = ElementRef.scoped("input");
    var empty = ElementRef.scoped("empty");
    var results = new ArrayList<SearchResult>();
    var list =
        div()
            .attr("class", "palette-results")
            .role(Role.REGION)
            .ariaLabel("Search navigation links");
    groupedItems.forEach((title, items) -> {
      var group =
          div()
              .attr("class", "palette-group")
              .child(div().attr("class", "palette-group-title").text(title));
      for (var item : items) {
        var ref = ElementRef.scoped("result-" + (results.size() + 1));
        var link = new SearchLink(title, item);
        results.add(new SearchResult(ref, link));
        group.child(resultLink(link).id(ref));
      }
      list.child(group);
    });
    var message = "No results found. Try another search.";
    var status =
        Elements.p().id(empty).attr("class", "palette-empty").boolAttr("hidden").role(Role.STATUS);
    list.child(emptySlot == null ? status.text(message) : status.child(emptySlot.render(message)));
    var close = "Esc, close search palette";
    var footer = footer().attr("class", "palette-footer");
    if (footerContent != null) {
      footer.child(footerContent);
    } else if (styled()) {
      footer.children(hint("↑ ↓", "navigate"), hint("↵", "select"), hint("Esc", "close"));
    }
    var host =
        Elements.dialog()
            .id(dialog)
            .closedBy(ClosedBy.ANY)
            .ariaLabel("Quick open command palette")
            .children(
                Elements.search()
                    .attr("class", "palette-header")
                    .onlyIf(styled(), el -> el.child(Icons.search()))
                    .children(
                        input(InputType.SEARCH)
                            .id(input)
                            .attr("class", "palette-input")
                            .attr("placeholder", placeholder)
                            .attr("autocomplete", "off")
                            .boolAttr("autofocus")
                            .ariaLabel("Search query"),
                        (styled()
                                ? Button.of(close, Formatting.keybinding("Esc"))
                                : Button.of(close, span("Esc")).unstyled())
                            .tone(Tone.NEUTRAL)
                            .variant(Variant.GHOST)
                            .size(Size.SM)
                            .command(dialog, BuiltinCommand.CLOSE)),
                list)
            .onlyIf(styled() || footerContent != null, el -> el.child(footer));
    return new SearchParts(host, input, empty, results);
  }

  private TagElement resultLink(SearchLink link) {
    var item = link.item();
    var anchor =
        a(item.href())
            .attr("class", "palette-item")
            .attr("data-search-source", "authored")
            .attr("data-search-text", link.searchText());
    if (resultSlot != null) {
      return anchor.ariaLabel(link.name()).child(resultSlot.render(new Result(link.group(), item)));
    }
    var main =
        div()
            .attr("class", "palette-item-main")
            .child(span().attr("class", "palette-item-title").text(item.title()))
            .ifPresent(
                item.description(),
                (el, text) -> el.child(span().attr("class", "palette-item-desc").text(text)));
    return anchor
        .child(main)
        .ifPresent(
            item.badge(),
            (el, text) -> el.child(styled() ? Badge.of(text).size(Size.SM) : span(text)));
  }

  /// One footer hint: `keys` followed by the `action` they perform.
  private static TagElement hint(String keys, String action) {
    return div()
        .flex()
        .itemsCenter()
        .gap(Tokens.SPACE_1)
        .children(Formatting.keybinding(keys), span().text(action));
  }

  @Override
  void configureBehavior(ScopeStyle scope) {
    Overlays.hideClosed(scope);
    scope
        .select(":scope .palette-group:not(:has(.palette-item:not([hidden])))", s -> s.hidden())
        .select(":scope .palette-item[hidden], :scope .palette-empty[hidden]", s -> s.hidden());
  }

  @Override
  void configureTheme(ScopeStyle scope) {
    Overlays.dialog(scope, s -> s.opacity(0).transform(Transform.scale(0.95)));
    scope
        .root(s ->
            s.styles(Overlays.PANEL)
                .insetBlockStart(CssLength.rem(5))
                .maxInlineSize(CssLength.rem(42))
                .inlineSize(CssLength.pct(100).minus(CssLength.rem(2)))
                .rounded(Tokens.RADIUS_XL)
                .overflow(Overflow.HIDDEN))
        .select(
            ":scope .palette-header",
            s ->
                s.flex()
                    .itemsCenter()
                    .gap(Tokens.SPACE_3)
                    .px(Tokens.SPACE_4)
                    .py(Tokens.SPACE_3)
                    .borderBlockEnd(Border.hairline(Tokens.BORDER_SUBTLE))
                    .textColor(Tokens.TEXT_MUTED))
        .select(
            ":scope .palette-input",
            s ->
                s.flexGrow(1)
                    .inlineSize(CssLength.zero())
                    .fontSize(Tokens.FONT_SIZE_MD)
                    .textColor(Tokens.TEXT_PRIMARY)
                    .bg(CssColor.transparent())
                    .border(Border.none())
                    .on(State.FOCUS_VISIBLE, f -> f.focusRing(Tokens.ACCENT_PRIMARY)))
        .select(
            ":scope .palette-results",
            s -> s.maxBlockSize(CssLength.rem(24)).overflowY(Overflow.AUTO).p(Tokens.SPACE_3))
        .select(
            ":scope .palette-group-title",
            s ->
                s.fontSize(Tokens.FONT_SIZE_XS)
                    .fontWeight(600)
                    .textColor(Tokens.TEXT_MUTED)
                    .px(Tokens.SPACE_3)
                    .py(Tokens.SPACE_1_5))
        .select(
            ":scope .palette-item",
            s ->
                s.flex()
                    .itemsCenter()
                    .justifyBetween()
                    .px(Tokens.SPACE_3)
                    .py(Tokens.SPACE_2_5)
                    .rounded(Tokens.RADIUS_LG)
                    .textColor(Tokens.TEXT_PRIMARY)
                    .textDecorationNone()
                    .cursor(Cursor.POINTER))
        .select(":scope .palette-item:hover", s -> s.bg(Tokens.SURFACE_SUBTLE))
        // The transparent outline is invisible until forced colors paint it, where the
        // background tint that marks focus is dropped.
        .select(
            ":scope .palette-item:focus-visible",
            s ->
                s.bg(Tokens.SURFACE_SUBTLE)
                    .outline(Border.solid(CssLength.px(2), CssColor.transparent()))
                    .outlineOffset(CssLength.px(-2)))
        .select(":scope .palette-item-main", s -> s.flex().flexCol().gap(CssLength.rem(0.15)))
        .select(":scope .palette-item-title", s -> s.fontSize(Tokens.FONT_SIZE_SM).fontWeight(500))
        .select(
            ":scope .palette-item-desc",
            s -> s.fontSize(Tokens.FONT_SIZE_XS).textColor(Tokens.TEXT_MUTED))
        .select(
            // The arrow of a result without a badge.
            ":scope .palette-item:has(> .palette-item-main:only-child)::after",
            s ->
                s.content(CssContent.decorative("→"))
                    .textColor(Tokens.TEXT_MUTED)
                    .fontSize(Tokens.FONT_SIZE_SM))
        .select(
            ":scope .palette-footer",
            s ->
                s.flex()
                    .itemsCenter()
                    .gap(Tokens.SPACE_4)
                    .px(Tokens.SPACE_4)
                    .py(Tokens.SPACE_2)
                    .borderBlockStart(Border.hairline(Tokens.BORDER_SUBTLE))
                    .bg(Tokens.SURFACE_SUBTLE)
                    .textColor(Tokens.TEXT_MUTED)
                    .fontSize(Tokens.FONT_SIZE_XS));
  }
}
