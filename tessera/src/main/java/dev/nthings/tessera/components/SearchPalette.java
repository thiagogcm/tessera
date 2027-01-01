package dev.nthings.tessera.components;

import static dev.nthings.tessera.core.Elements.a;
import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.core.Elements.footer;
import static dev.nthings.tessera.core.Elements.input;
import static dev.nthings.tessera.core.Elements.span;

import com.google.errorprone.annotations.CheckReturnValue;
import dev.nthings.tessera.core.BuiltinCommand;
import dev.nthings.tessera.core.ClosedBy;
import dev.nthings.tessera.core.Content;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.InputType;
import dev.nthings.tessera.core.Role;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.core.ViewContext;
import dev.nthings.tessera.css.Border;
import dev.nthings.tessera.css.CssColor;
import dev.nthings.tessera.css.CssContent;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.Cursor;
import dev.nthings.tessera.css.Overflow;
import dev.nthings.tessera.css.State;
import dev.nthings.tessera.css.Tokens;
import dev.nthings.tessera.css.Tone;
import dev.nthings.tessera.internal.authoring.AuthoringAccess;
import dev.nthings.tessera.internal.authoring.BundledBehavior;
import dev.nthings.tessera.internal.components.Icons;
import dev.nthings.tessera.internal.components.WidgetBridge;
import dev.nthings.tessera.internal.components.WidgetBridge.SearchParts;
import dev.nthings.tessera.internal.components.WidgetBridge.SearchResult;
import dev.nthings.tessera.internal.css.Tint;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;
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

  /// The matched text in the description of an [#INDEXED_RESULT]. It has no box, so only colors and
  /// text decorations apply.
  public static final ComponentPart<SearchPalette> MATCH =
      new ComponentPart<>(DESCRIPTION.selector() + "::highlight(tessera-search-match)");

  /// Close of this SearchPalette.
  public static final ComponentPart<SearchPalette> CLOSE =
      new ComponentPart<>(":scope .palette-header > button[command=close]");

  /// An authored search result with its containing group.
  public record Result(String group, Item item) {}

  private @Nullable Slot<Result> resultSlot;
  private @Nullable Slot<String> triggerSlot;
  private @Nullable Slot<String> emptySlot;
  private @Nullable Content footerContent;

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
  public SearchPalette footerContent(Content content) {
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
  private String label = "Quick open command palette";
  private String inputLabel = "Search query";
  private String resultsLabel = "Search navigation links";
  private String closeLabel = "Esc, close search palette";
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

  /// Sets the accessible name of the dialog. The default is `Quick open command palette`.
  public SearchPalette label(String label) {
    this.label = label;
    return this;
  }

  /// Sets the accessible name of the search field. The default is `Search query`.
  public SearchPalette inputLabel(String label) {
    this.inputLabel = label;
    return this;
  }

  /// Sets the accessible name of the list of links. The default is `Search navigation links`.
  public SearchPalette resultsLabel(String label) {
    this.resultsLabel = label;
    return this;
  }

  /// Sets the accessible name of the close button, which shows `Esc`. Start with that text, so
  /// speech input finds the button by what it shows. The default is `Esc, close search palette`.
  public SearchPalette closeLabel(String label) {
    this.closeLabel = label;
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
    return opener(Button.icon(triggerLabel, Icons.search()), shortcuts);
  }

  /// Creates a button that opens the palette with `command="show-modal"`, showing the trigger label
  /// and a hint for the first of its [#shortcuts(Shortcut...)]. The button's `aria-keyshortcuts`
  /// lists every shortcut, and in a static document the palette's script opens the first palette
  /// whose trigger advertises the chord pressed. Returns a plain [TagElement].
  public TagElement triggerButton() {
    return triggerButton(shortcuts);
  }

  TagElement triggerButton(List<Shortcut> shortcuts) {
    if (triggerSlot != null || !styled()) {
      return opener(
          Button.of(triggerLabel, triggerSlot).tone(Tone.NEUTRAL).variant(Variant.OUTLINE),
          shortcuts);
    }
    var content = new ArrayList<Content>();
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
    return opener(
            Button.showing(content.toArray(Content[]::new))
                .tone(Tone.NEUTRAL)
                .variant(Variant.OUTLINE),
            shortcuts)
        .justifyStart()
        .bg(Tokens.SURFACE_CARD)
        .textColor(Tokens.TEXT_MUTED)
        .fontWeight(400);
  }

  /// The element of `trigger`, set to open this palette and to advertise its shortcuts.
  private TagElement opener(Button trigger, List<Shortcut> shortcuts) {
    return trigger
        .onlyIf(!styled(), Button::unstyled)
        .command(dialog, BuiltinCommand.SHOW_MODAL)
        .toTagElement()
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
    var list = div().attr("class", "palette-results").role(Role.REGION).ariaLabel(resultsLabel);
    groupedItems.forEach((title, items) -> {
      var group =
          div()
              .attr("class", "palette-group")
              .child(div().attr("class", "palette-group-title").text(title));
      for (var item : items) {
        var ref = ElementRef.scoped("result-" + (results.size() + 1));
        // The accessible name, the same whether the default layout or a slot renders the result.
        var name =
            Stream.of(item.title(), item.description(), item.badge())
                .filter(Objects::nonNull)
                .collect(Collectors.joining(" "));
        // Search matches the model even when a custom result omits or decorates a field.
        var text = title + " " + name;
        var result = new Result(title, item);
        results.add(new SearchResult(ref, result, text));
        group.child(resultLink(result, name).id(ref).attr("data-search-text", text));
      }
      list.child(group);
    });
    var message = "No results found. Try another search.";
    var status =
        Elements.p().id(empty).attr("class", "palette-empty").boolAttr("hidden").role(Role.STATUS);
    list.child(emptySlot == null ? status.text(message) : status.child(emptySlot.render(message)));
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
            .ariaLabel(label)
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
                            .ariaLabel(inputLabel),
                        (styled()
                                ? Button.of(closeLabel, Formatting.keybinding("Esc"))
                                : Button.of(closeLabel, span("Esc")).unstyled())
                            .tone(Tone.NEUTRAL)
                            .variant(Variant.GHOST)
                            .size(Size.SM)
                            .command(dialog, BuiltinCommand.CLOSE)),
                list)
            .onlyIf(styled() || footerContent != null, el -> el.child(footer));
    return new SearchParts(host, input, empty, results);
  }

  private TagElement resultLink(Result result, String name) {
    var item = result.item();
    var anchor =
        a(item.href()).attr("class", "palette-item").attr("data-search-source", "authored");
    if (resultSlot != null) {
      return anchor.ariaLabel(name).child(resultSlot.render(result));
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
  void configureBehavior(ComponentStyle<SearchPalette> scope) {
    Overlays.hideClosed(scope);
    scope
        .select(":scope .palette-group:not(:has(.palette-item:not([hidden])))", s -> s.hidden())
        .select(":scope .palette-item[hidden], :scope .palette-empty[hidden]", s -> s.hidden());
  }

  @Override
  void configureTheme(ComponentStyle<SearchPalette> scope) {
    Overlays.centered(scope, CssLength.rem(42));
    scope
        .root(s -> s.insetBlockStart(CssLength.rem(5)).overflow(Overflow.HIDDEN))
        .part(
            HEADER,
            s ->
                s.flex()
                    .itemsCenter()
                    .gap(Tokens.SPACE_3)
                    .px(Tokens.SPACE_4)
                    .py(Tokens.SPACE_3)
                    .borderBlockEnd(Border.hairline(Tokens.BORDER_SUBTLE))
                    .textColor(Tokens.TEXT_MUTED))
        .part(
            INPUT,
            s ->
                s.flexGrow(1)
                    .inlineSize(CssLength.zero())
                    .fontSize(Tokens.FONT_SIZE_MD)
                    .textColor(Tokens.TEXT_PRIMARY)
                    .bg(CssColor.transparent())
                    .border(Border.none())
                    .on(State.FOCUS_VISIBLE, f -> f.focusRing(Tokens.ACCENT_PRIMARY)))
        .part(
            RESULTS,
            s -> s.maxBlockSize(CssLength.rem(24)).overflowY(Overflow.AUTO).p(Tokens.SPACE_3))
        .part(
            GROUP_TITLE,
            s ->
                s.fontSize(Tokens.FONT_SIZE_XS)
                    .fontWeight(600)
                    .textColor(Tokens.TEXT_MUTED)
                    .px(Tokens.SPACE_3)
                    .py(Tokens.SPACE_1_5))
        .part(
            RESULT,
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
        .select(RESULT.selector() + ":hover", s -> s.bg(Tokens.SURFACE_SUBTLE))
        // The transparent outline is invisible until forced colors paint it, where the
        // background tint that marks focus is dropped.
        .select(
            RESULT.selector() + ":focus-visible",
            s ->
                s.bg(Tokens.SURFACE_SUBTLE)
                    .outline(Border.solid(CssLength.px(2), CssColor.transparent()))
                    .outlineOffset(CssLength.px(-2)))
        .select(":scope .palette-item-main", s -> s.flex().flexCol().gap(CssLength.rem(0.15)))
        .part(RESULT_TITLE, s -> s.fontSize(Tokens.FONT_SIZE_SM).fontWeight(500))
        .part(DESCRIPTION, s -> s.fontSize(Tokens.FONT_SIZE_XS).textColor(Tokens.TEXT_MUTED))
        .part(MATCH, s -> s.bg(Tint.HIGHLIGHT.fill(Tone.ACCENT)).textColor(Tokens.TEXT_PRIMARY))
        .select(
            // The arrow of a result without a badge.
            RESULT.selector() + ":has(> .palette-item-main:only-child)::after",
            s ->
                s.content(CssContent.decorative("→"))
                    .textColor(Tokens.TEXT_MUTED)
                    .fontSize(Tokens.FONT_SIZE_SM))
        .part(
            FOOTER,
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
