package dev.nthings.tessera.internal.engine;

import dev.nthings.tessera.core.Role;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/// What WAI-ARIA and DPUB-ARIA say about an element with one role: whether it needs an accessible
/// name, whether it is a landmark that repeats on a page only under distinct names, the roles it
/// must contain one of, and the `aria-*` attributes it requires. Those and `optionalAria` are the
/// attributes it supports beyond the global ones.
record RoleRules(
    Naming naming,
    boolean namedLandmark,
    Set<Role> requiredChildren,
    Set<String> requiredAria,
    Set<String> optionalAria) {

  /// Whether a role must have an accessible name, and what can supply it.
  enum Naming {
    OPTIONAL,
    AUTHOR,
    AUTHOR_OR_CONTENT
  }

  private static final Set<String> GLOBAL_ARIA =
      Set.of(
          "aria-atomic",
          "aria-busy",
          "aria-controls",
          "aria-current",
          "aria-describedby",
          "aria-details",
          "aria-disabled",
          "aria-errormessage",
          "aria-flowto",
          "aria-haspopup",
          "aria-hidden",
          "aria-invalid",
          "aria-keyshortcuts",
          "aria-label",
          "aria-labelledby",
          "aria-live",
          "aria-owns",
          "aria-relevant",
          "aria-roledescription");

  private static final RoleRules PLAIN =
      new RoleRules(Naming.OPTIONAL, false, Set.of(), Set.of(), Set.of());
  private static final RoleRules NAMED = PLAIN.withNaming(Naming.AUTHOR);
  private static final RoleRules CONTENT_NAMED = PLAIN.withNaming(Naming.AUTHOR_OR_CONTENT);

  private static final Map<Role, RoleRules> BY_ROLE = new EnumMap<>(Role.class);

  static {
    for (var role : Role.values()) {
      BY_ROLE.put(role, define(role));
    }
  }

  static RoleRules of(Role role) {
    return Objects.requireNonNull(BY_ROLE.get(role));
  }

  boolean supports(String aria) {
    return GLOBAL_ARIA.contains(aria) || requiredAria.contains(aria) || optionalAria.contains(aria);
  }

  private static RoleRules define(Role role) {
    return switch (role) {
      case BANNER,
          CONTENTINFO,
          MAIN,
          TABPANEL,
          NONE,
          NOTE,
          PRESENTATION,
          TOOLTIP,
          ALERT,
          STATUS,
          DOC_FOOTNOTE ->
          PLAIN;
      case COMPLEMENTARY, NAVIGATION, SEARCH -> PLAIN.asNamedLandmark();
      case FORM, REGION -> NAMED.asNamedLandmark();
      case IMG -> NAMED;
      case BUTTON -> CONTENT_NAMED.allowing("aria-expanded", "aria-pressed");
      case LINK, DOC_BACKLINK, DOC_NOTEREF -> CONTENT_NAMED.allowing("aria-expanded");
      case HEADING -> CONTENT_NAMED.requiring("aria-level");
      case CHECKBOX, SWITCH ->
          CONTENT_NAMED.requiring("aria-checked").allowing("aria-readonly", "aria-required");
      case RADIO ->
          CONTENT_NAMED.requiring("aria-checked").allowing("aria-posinset", "aria-setsize");
      case RADIOGROUP ->
          PLAIN
              .containing(Role.RADIO)
              .allowing("aria-activedescendant", "aria-readonly", "aria-required");
      case GROUP -> PLAIN.allowing("aria-activedescendant", "aria-readonly", "aria-required");
      case COMBOBOX ->
          NAMED.allowing(
              "aria-activedescendant",
              "aria-autocomplete",
              "aria-expanded",
              "aria-readonly",
              "aria-required");
      case LISTBOX ->
          NAMED
              .containing(Role.OPTION)
              .allowing(
                  "aria-activedescendant",
                  "aria-expanded",
                  "aria-multiselectable",
                  "aria-orientation",
                  "aria-readonly",
                  "aria-required");
      case OPTION ->
          CONTENT_NAMED
              .requiring("aria-selected")
              .allowing("aria-checked", "aria-posinset", "aria-setsize");
      case MENU, MENUBAR ->
          PLAIN
              .containing(Role.MENUITEM, Role.MENUITEMCHECKBOX, Role.MENUITEMRADIO)
              .allowing("aria-activedescendant", "aria-expanded", "aria-orientation");
      case MENUITEM -> CONTENT_NAMED.allowing("aria-expanded", "aria-posinset", "aria-setsize");
      case MENUITEMCHECKBOX, MENUITEMRADIO ->
          CONTENT_NAMED
              .requiring("aria-checked")
              .allowing("aria-expanded", "aria-posinset", "aria-setsize");
      case TABLIST ->
          PLAIN
              .containing(Role.TAB)
              .allowing(
                  "aria-activedescendant",
                  "aria-level",
                  "aria-multiselectable",
                  "aria-orientation");
      case TAB ->
          CONTENT_NAMED
              .requiring("aria-selected")
              .allowing("aria-expanded", "aria-posinset", "aria-setsize");
      case TREE ->
          NAMED
              .containing(Role.TREEITEM)
              .allowing(
                  "aria-activedescendant",
                  "aria-multiselectable",
                  "aria-orientation",
                  "aria-required");
      case TREEITEM ->
          CONTENT_NAMED.allowing(
              "aria-checked",
              "aria-expanded",
              "aria-level",
              "aria-posinset",
              "aria-selected",
              "aria-setsize");
      case SLIDER ->
          NAMED
              .requiring("aria-valuenow")
              .allowing(
                  "aria-orientation",
                  "aria-readonly",
                  "aria-valuemax",
                  "aria-valuemin",
                  "aria-valuetext");
      case SPINBUTTON ->
          NAMED
              .requiring("aria-valuenow")
              .allowing(
                  "aria-activedescendant",
                  "aria-readonly",
                  "aria-required",
                  "aria-valuemax",
                  "aria-valuemin",
                  "aria-valuetext");
      case PROGRESSBAR ->
          NAMED.allowing("aria-valuemax", "aria-valuemin", "aria-valuenow", "aria-valuetext");
      case TEXTBOX, SEARCHBOX ->
          NAMED.allowing(
              "aria-activedescendant",
              "aria-autocomplete",
              "aria-multiline",
              "aria-placeholder",
              "aria-readonly",
              "aria-required");
      case ALERTDIALOG, DIALOG -> NAMED.allowing("aria-modal");
      case LIST -> PLAIN.containing(Role.LISTITEM);
      case LISTITEM -> PLAIN.allowing("aria-level", "aria-posinset", "aria-setsize");
      case ARTICLE -> PLAIN.allowing("aria-posinset", "aria-setsize");
      case SEPARATOR ->
          PLAIN.allowing(
              "aria-orientation",
              "aria-valuemax",
              "aria-valuemin",
              "aria-valuenow",
              "aria-valuetext");
      case TABLE -> PLAIN.allowing("aria-colcount", "aria-rowcount");
      case DOC_ENDNOTES -> PLAIN.containing(Role.LIST);
    };
  }

  private RoleRules withNaming(Naming naming) {
    return new RoleRules(naming, namedLandmark, requiredChildren, requiredAria, optionalAria);
  }

  private RoleRules asNamedLandmark() {
    return new RoleRules(naming, true, requiredChildren, requiredAria, optionalAria);
  }

  private RoleRules containing(Role... roles) {
    return new RoleRules(naming, namedLandmark, Set.of(roles), requiredAria, optionalAria);
  }

  private RoleRules requiring(String... aria) {
    return new RoleRules(naming, namedLandmark, requiredChildren, Set.of(aria), optionalAria);
  }

  private RoleRules allowing(String... aria) {
    return new RoleRules(naming, namedLandmark, requiredChildren, requiredAria, Set.of(aria));
  }
}
