package dev.nthings.tessera.components;

import static dev.nthings.tessera.core.Elements.button;
import static dev.nthings.tessera.core.Elements.div;

import dev.nthings.tessera.core.Content;
import dev.nthings.tessera.core.Element;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.Role;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.core.ViewContext;
import dev.nthings.tessera.css.Anchor;
import dev.nthings.tessera.css.Border;
import dev.nthings.tessera.css.CssColor;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.Cursor;
import dev.nthings.tessera.css.Overflow;
import dev.nthings.tessera.css.State;
import dev.nthings.tessera.css.Tokens;
import dev.nthings.tessera.css.WhiteSpace;
import dev.nthings.tessera.internal.authoring.AuthoringAccess;
import dev.nthings.tessera.internal.authoring.BundledBehavior;
import dev.nthings.tessera.internal.components.WidgetBridge.TabPart;
import dev.nthings.tessera.internal.components.WidgetBridge.TabsParts;
import dev.nthings.tessera.internal.foundation.Identifiers;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import org.jspecify.annotations.Nullable;

/// In-page tabs that switch between panels of content, following the ARIA tabs pattern. Create one
/// with [#of(String)] and add tabs with [#tab(String, String, Content)]; the first enabled tab
/// starts selected unless you call [#initialSelected(String)]. All panels are in the page. The
/// panel of an enabled tab stays searchable while it is closed: when find in page or a link reaches
/// its content, its tab is selected. Arrow, Home and End keys move between tabs, which HTML does
/// not do on its own, so a static document loads the `tessera-tabs` page script. Until that script
/// loads, and in a browser root, which does not load it, the tab bar is hidden and every panel is
/// visible. Tabs without any tab report `empty-content-tabs`. Two tabs whose keys give the same id
/// suffix report `duplicate-tab`.
///
/// Each tab's key becomes the id suffix, `<id>--tab-<key>` and `<id>--panel-<key>`, so inserting a
/// tab does not rename the others. Characters outside `[A-Za-z0-9_-]` become `-` and runs of `-`
/// collapse to one, so `c++` and `c#` collide. Without a [#scopeId(String)], the compiler numbers
/// instances `content-tabs-<n>`.
public final class ContentTabs extends CustomizableScope<ContentTabs> {

  /// The row of tab buttons inside this component's scope.
  public static final ComponentPart<ContentTabs> TAB_LIST =
      new ComponentPart<>(":scope > .tab-bar");

  /// Each tab button inside this component's scope.
  public static final ComponentPart.Child<ContentTabs> TAB = TAB_LIST.child("[role=\"tab\"]");

  /// A tab's decorative icon.
  public static final ComponentPart.Child<ContentTabs> ICON = TAB.child(".tab-icon");

  /// Direct element roots returned by the custom tab label slot. Plain text has no element box.
  public static final ComponentPart.Child<ContentTabs> LABEL = TAB.child(":not(.tab-icon)");

  /// The selected tab button inside this component's scope.
  public static final ComponentPart<ContentTabs> SELECTED_TAB =
      new ComponentPart<>(TAB.selector() + "[aria-selected=\"true\"]");

  /// Each content panel inside this component's scope.
  public static final ComponentPart<ContentTabs> PANEL =
      new ComponentPart<>(":scope > [role=\"tabpanel\"]");

  /// The sliding selection indicator inside this component's scope.
  public static final ComponentPart<ContentTabs> UNDERLINE =
      new ComponentPart<>(TAB_LIST.selector() + "::before");

  /// The selected tab's anchor; each bar's underline is positioned inside its own tab bar.
  private static final Anchor ACTIVE = Anchor.named("tessera-active-tab");

  /// Whether navigating to a tab also selects it. In manual mode, Enter or Space selects it.
  public enum Activation {
    AUTOMATIC,
    MANUAL
  }

  /// Stable label data. Style the current selection with [#SELECTED_TAB] so it changes immediately
  /// on both static pages and live roots.
  public record TabLabel(String key, String label, boolean disabled) {}

  private @Nullable Slot<TabLabel> labelSlot;

  /// Replaces the label inside each tab button, after any decorative icon. The original label still
  /// names the button and panel. Use non-interactive phrasing content.
  public ContentTabs tabLabel(Slot<TabLabel> slot) {
    labelSlot = slot;
    return this;
  }

  /// A disabled tab button.
  public static final ComponentPart<ContentTabs> DISABLED_TAB =
      new ComponentPart<>(TAB.selector() + ":disabled");

  private record Panel(
      String key, String label, @Nullable Element icon, Element content, boolean disabled) {}

  private final String label;
  private final List<Panel> panels = new ArrayList<>();
  private @Nullable String selected;
  private Activation activation = Activation.AUTOMATIC;

  private ContentTabs(String label) {
    this.label = label;
  }

  /// Creates empty tabs whose tab list is named `label`.
  public static ContentTabs of(String label) {
    return new ContentTabs(label);
  }

  /// Adds a tab with the stable id suffix `key`, showing `label`, whose panel holds `content`.
  /// Throws IllegalArgumentException if `key` is blank.
  public ContentTabs tab(String key, String label, Content content) {
    return add(key, label, null, content, false);
  }

  /// Places a decorative icon before the visible label. Supply non-interactive phrasing content,
  /// such as an [Icon] SVG or an [Image]. The label alone names the tab and its panel.
  public ContentTabs tab(String key, String label, Content icon, Content content) {
    return add(key, label, icon.intoElement(), content, false);
  }

  /// Adds a disabled tab, which cannot be selected or receive roving keyboard focus.
  public ContentTabs disabledTab(String key, String label, Content content) {
    return add(key, label, null, content, true);
  }

  /// Adds a disabled tab with a decorative icon before its label.
  public ContentTabs disabledTab(String key, String label, Content icon, Content content) {
    return add(key, label, icon.intoElement(), content, true);
  }

  /// Selects an enabled tab on first render. An absent or disabled key reports `tab-selection`.
  public ContentTabs initialSelected(String key) {
    selected = key;
    return this;
  }

  /// Sets how arrow, Home and End keys activate tabs. Defaults to automatic activation.
  public ContentTabs activation(Activation activation) {
    this.activation = activation;
    return this;
  }

  private ContentTabs add(
      String key, String label, @Nullable Element icon, Content content, boolean disabled) {
    if (key.isBlank()) {
      throw new IllegalArgumentException("A tab key must not be blank");
    }
    panels.add(new Panel(key, label, icon, content.intoElement(), disabled));
    return this;
  }

  @Override
  public ContentTabs self() {
    return this;
  }

  @Override
  void configureTheme(ComponentStyle<ContentTabs> scope) {
    scope
        .root(s ->
            s.flex()
                .flexCol()
                .rounded(Tokens.RADIUS_XL)
                .bg(Tokens.SURFACE_CARD)
                .border(Border.hairline(Tokens.BORDER_SUBTLE))
                .overflow(Overflow.CLIP))
        .part(
            TAB_LIST,
            s ->
                s.flex()
                    .flexWrap()
                    .itemsCenter()
                    .gap(Tokens.SPACE_1)
                    .px(Tokens.SPACE_4)
                    .pt(Tokens.SPACE_2)
                    .relative()
                    .borderBlockEnd(Border.hairline(Tokens.BORDER_SUBTLE))
                    .bg(Tokens.SURFACE_SUBTLE))
        .part(
            TAB,
            s ->
                s.inlineFlex()
                    .itemsCenter()
                    .gap(Tokens.SPACE_2)
                    .px(Tokens.SPACE_3_5)
                    .py(Tokens.SPACE_2_5)
                    .bg(CssColor.transparent())
                    .border(Border.none())
                    .textColor(Tokens.TEXT_MUTED)
                    .fontSize(Tokens.FONT_SIZE_SM)
                    .fontWeight(500)
                    .whiteSpace(WhiteSpace.NOWRAP)
                    .cursor(Cursor.POINTER)
                    .on(State.HOVER, h -> h.bg(Tokens.SURFACE_CARD).textColor(Tokens.TEXT_PRIMARY))
                    .on(State.FOCUS_VISIBLE, f -> f.focusRing(Tokens.ACCENT_PRIMARY)))
        .part(ICON, s -> s.inlineFlex().itemsCenter().justifyCenter())
        .part(SELECTED_TAB, s -> s.anchorName(ACTIVE).textColor(Tokens.ACCENT_TEXT).fontWeight(600))
        .part(PANEL, s -> s.p(Tokens.SPACE_5));
    TabUnderline.apply(scope, UNDERLINE.selector(), ACTIVE);
  }

  @Override
  void configureBehavior(ComponentStyle<ContentTabs> scope) {
    // A panel layout such as display:grid must not expose an inactive panel after upgrade. The
    // browser finds text only in a panel that has a box, so a findable one leaves the layout.
    scope
        .select(":scope:not(:defined) > .tab-bar", s -> s.hidden())
        .select(
            ":scope:not(:defined) > [role=\"tabpanel\"][hidden]", s -> s.block().contentVisible())
        .select(":scope:defined > [role=\"tabpanel\"][hidden]", s -> s.hidden())
        .select(
            ":scope:defined > [role=\"tabpanel\"][hidden=\"until-found\"]",
            s -> s.block().visuallyHidden().minBlockSize(CssLength.zero()));
  }

  @Override
  TagElement expand(ViewContext context) {
    if (panels.isEmpty()) {
      context.report(
          "empty-content-tabs",
          "ContentTabs '" + label + "' has no tabs",
          "Add at least one tab with tab(key, label, content).");
    }
    if (selected != null && !enabledKeys().contains(selected)) {
      reportSelection(context);
    }
    var root = render(context, selected, false, true).host();
    // Static pages upgrade the host to `<tessera-tabs>`; raw browser placement keeps the readable
    // `:not(:defined)` fallback. A live adapter owns the behavior of its own tabs.
    AuthoringAccess.get().tag(root).behavior = BundledBehavior.TABS;
    return root.onlyIf(manual(), el -> el.attr("data-activation", "manual"));
  }

  /// The live parts. A browser root owns the tab set over time, so it may have no tabs and a stale
  /// `initialSelected` falls back to the first enabled tab; only a bound selection must name an
  /// enabled tab.
  TabsParts parts(ViewContext context, boolean controlled, @Nullable String selection) {
    var enabled = enabledKeys();
    if (controlled && (selection != null ? !enabled.contains(selection) : !enabled.isEmpty())) {
      reportSelection(context);
    }
    return render(context, controlled ? selection : selected, true, !controlled);
  }

  private boolean manual() {
    return activation == Activation.MANUAL;
  }

  private List<String> enabledKeys() {
    return panels.stream().filter(panel -> !panel.disabled()).map(Panel::key).toList();
  }

  private void reportSelection(ViewContext context) {
    context.report(
        "tab-selection",
        "Selection for ContentTabs '" + label + "' must name an enabled tab",
        "Supply an enabled tab key, or an empty selection when every tab is disabled or absent.");
  }

  /// Lays out the tabs with `initial` selected, or the first enabled tab when it does not name one.
  /// Keyed content is id-scoped by its key, so only a live root, which needs tabs and panels to
  /// keep their DOM across edits, asks for `keyed` ones: documents keep the `<id>--tab-<key>` ids.
  /// The browser opens a `findable` panel by itself, so an application that owns the selection has
  /// none.
  private TabsParts render(
      ViewContext context, @Nullable String initial, boolean keyed, boolean findable) {
    var enabled = enabledKeys();
    var selection =
        enabled.contains(initial) ? initial : enabled.isEmpty() ? null : enabled.getFirst();
    var parts = new ArrayList<TabPart>(panels.size());
    var root = div();
    var tabBar = div().attr("class", "tab-bar").role(Role.TABLIST).ariaLabel(label);
    if (!panels.isEmpty()) {
      root.child(tabBar);
    }
    var seen = new HashMap<String, String>();

    for (var panel : panels) {
      var earlier = seen.putIfAbsent(Identifiers.sanitizeLocalId(panel.key()), panel.key());
      if (earlier != null) {
        context.report(
            "duplicate-tab",
            earlier.equals(panel.key())
                ? "Duplicate tab key '" + panel.key() + "'"
                : "Tab keys '" + earlier + "' and '" + panel.key() + "' give the same tab id",
            "Give each tab of this ContentTabs a key that differs in letters, digits, '_' or '-'.");
      }
      var tabRef = ElementRef.scoped("tab-" + panel.key());
      var panelRef = ElementRef.scoped("panel-" + panel.key());
      var isSelected = panel.key().equals(selection);
      var tab =
          button()
              .id(tabRef)
              .role(Role.TAB)
              .ariaSelected(isSelected)
              .ariaControls(panelRef)
              .tabIndex(isSelected ? 0 : -1)
              .onlyIf(panel.disabled(), el -> el.boolAttr("disabled"));
      var icon = panel.icon();
      if (icon != null) {
        tab.child(Elements.span().attr("class", "tab-icon").ariaHidden(true).child(icon));
      }
      if (labelSlot == null) {
        tab.text(panel.label());
      } else {
        tab.ariaLabel(panel.label())
            .child(labelSlot.render(new TabLabel(panel.key(), panel.label(), panel.disabled())));
      }
      var closed = findable && !panel.disabled() ? "until-found" : "";
      var contents =
          div()
              .id(panelRef)
              .role(Role.TABPANEL)
              .ariaLabelledBy(tabRef)
              .tabIndex(isSelected ? 0 : -1)
              .onlyIf(!isSelected, el -> el.attr("hidden", closed))
              .child(panel.content());
      tabBar.child(keyed ? tab.key(panel.key()) : tab);
      root.child(keyed ? contents.key(panel.key()) : contents);
      parts.add(new TabPart(panel.key(), !panel.disabled(), tabRef, panelRef));
    }
    return new TabsParts(root, parts, selection, manual());
  }
}
