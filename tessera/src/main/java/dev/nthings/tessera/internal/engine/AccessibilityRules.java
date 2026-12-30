package dev.nthings.tessera.internal.engine;

import dev.nthings.tessera.core.HtmlTag;
import dev.nthings.tessera.core.Role;
import dev.nthings.tessera.diagnostic.EditorialRule;
import dev.nthings.tessera.internal.engine.LinkedNode.Tag;
import dev.nthings.tessera.internal.engine.LinkedNode.Text;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/// Accessibility contracts on the linked tree: role requirements, landmark and heading structure,
/// focus order, label targets and controls nested in links and buttons.
///
/// Role rules apply to elements that declare a role; native elements are checked where their
/// semantics are unambiguous (`<dialog>`, headings, form fields, landmarks, `<label for>`).
final class AccessibilityRules {

  private static final Map<String, Role> ROLES_BY_WIRE =
      Stream.of(Role.values())
          .collect(Collectors.toUnmodifiableMap(Role::wireValue, Function.identity()));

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

  private static final Set<Role> NAME_REQUIRED =
      EnumSet.of(
          Role.FORM,
          Role.REGION,
          Role.BUTTON,
          Role.CHECKBOX,
          Role.COMBOBOX,
          Role.LINK,
          Role.LISTBOX,
          Role.MENUITEM,
          Role.MENUITEMCHECKBOX,
          Role.MENUITEMRADIO,
          Role.OPTION,
          Role.PROGRESSBAR,
          Role.RADIO,
          Role.SEARCHBOX,
          Role.SLIDER,
          Role.SPINBUTTON,
          Role.SWITCH,
          Role.TAB,
          Role.TEXTBOX,
          Role.TREE,
          Role.TREEITEM,
          Role.HEADING,
          Role.IMG,
          Role.ALERTDIALOG,
          Role.DIALOG,
          Role.DOC_BACKLINK,
          Role.DOC_NOTEREF);

  private static final Set<Role> NAMED_FROM_CONTENT =
      EnumSet.of(
          Role.BUTTON,
          Role.CHECKBOX,
          Role.LINK,
          Role.MENUITEM,
          Role.MENUITEMCHECKBOX,
          Role.MENUITEMRADIO,
          Role.OPTION,
          Role.RADIO,
          Role.SWITCH,
          Role.TAB,
          Role.TREEITEM,
          Role.HEADING,
          Role.TOOLTIP,
          Role.DOC_BACKLINK,
          Role.DOC_NOTEREF);

  private static final Set<Role> NAMED_LANDMARKS =
      Set.of(Role.NAVIGATION, Role.COMPLEMENTARY, Role.SEARCH, Role.FORM, Role.REGION);

  private final ViewValidation state;
  private final Map<Role, List<Landmark>> landmarks = new EnumMap<>(Role.class);
  private final List<Heading> headings = new ArrayList<>();
  private final boolean document;
  private int mainLandmarks;

  private AccessibilityRules(ViewValidation state, boolean document) {
    this.state = state;
    this.document = document;
  }

  private record Landmark(Tag<?> tag, @Nullable String name) {}

  private record Heading(Tag<?> tag, int level) {}

  /// Checks the body of a document or mounted root; `<head>` content has no accessibility tree.
  /// Only a whole `document` has a landmark and heading structure to check.
  static void check(List<? extends LinkedNode<?>> body, ViewValidation state, boolean document) {
    var rules = new AccessibilityRules(state, document);
    rules.visit(body, Context.ROOT);
    if (document) {
      rules.checkLandmarks();
      rules.checkHeadings();
    }
  }

  /// What the surrounding elements imply for a node: `labelled` inside a `<label>`; `hidden` inside
  /// an `aria-hidden` subtree, which has no accessibility tree; `detached` inside a dialog or
  /// popover too, whose landmarks and headings are no part of the page's outline. `control` is the
  /// nearest link or button around the node.
  private record Context(
      boolean labelled, boolean hidden, boolean detached, @Nullable Tag<?> control) {
    static final Context ROOT = new Context(false, false, false, null);

    Context within(Tag<?> tag) {
      var ariaHidden = hidden || isAriaHidden(tag);
      return new Context(
          labelled || tag.tag() == HtmlTag.LABEL,
          ariaHidden,
          detached
              || ariaHidden
              || tag.tag() == HtmlTag.DIALOG
              || tag.attributes().containsKey("popover"),
          tag.tag() == HtmlTag.A || tag.tag() == HtmlTag.BUTTON ? tag : control);
    }
  }

  private static boolean isAriaHidden(Tag<?> tag) {
    return "true".equals(tag.attributes().get("aria-hidden"));
  }

  private void visit(List<? extends LinkedNode<?>> nodes, Context context) {
    for (var node : nodes) {
      switch (node) {
        case Text<?> _, LinkedNode.Special<?> _ -> {}
        case LinkedNode.Group<?> group -> visit(group.children(), context);
        case Tag<?> tag -> {
          checkTag(tag, context);
          var children = tag.children();
          if (!children.isEmpty()
              && !(children.size() == 1 && children.getFirst() instanceof Text<?>)) {
            visit(children, context.within(tag));
          }
        }
      }
    }
  }

  private void checkTag(Tag<?> tag, Context context) {
    checkTabIndex(tag);
    if (context.control() != null) {
      checkNesting(tag, context.control());
    }
    if (tag.tag() == HtmlTag.LABEL) {
      checkLabelTarget(tag);
    }
    var hidden = isAriaHidden(tag);
    if (hidden) {
      checkHiddenFocus(tag);
    }

    var explicit = explicitRole(tag);
    if (explicit != null) {
      checkDeclaredRole(tag, explicit);
    }
    var role = explicit != null ? explicit : implicitRole(tag);
    if (!hidden
        && !context.hidden()
        && needsName(tag, explicit, role)
        && !hasName(tag, role, context)) {
      state.report(
          tag.location(),
          "role-name-required",
          describe(tag) + " has no accessible name",
          nameFix(tag, role));
    }
    if (role != null && document && !context.detached()) {
      recordStructure(tag, role);
    }
  }

  /// Whether `tag` must have an accessible name. `role` is the `explicit` one, or else the native
  /// one, which counts only for the elements listed here.
  private static boolean needsName(Tag<?> tag, @Nullable Role explicit, @Nullable Role role) {
    if (tag.tag() == HtmlTag.IFRAME) {
      // A frame has no native role, but is announced unless it is declared presentational.
      return explicit != Role.NONE && explicit != Role.PRESENTATION;
    }
    return role != null
        && NAME_REQUIRED.contains(role)
        && (explicit != null
            || tag.tag() == HtmlTag.A
            || tag.tag() == HtmlTag.BUTTON
            || tag.tag() == HtmlTag.DIALOG
            || isField(tag)
            || tag.tag().headingLevel() > 0);
  }

  private static boolean isField(Tag<?> tag) {
    return tag.tag() == HtmlTag.INPUT
        || tag.tag() == HtmlTag.SELECT
        || tag.tag() == HtmlTag.TEXTAREA;
  }

  private static String nameFix(Tag<?> tag, @Nullable Role role) {
    if (tag.tag() == HtmlTag.IFRAME) {
      return "Add .title(...) saying what the frame shows.";
    }
    if (tag.tag() == HtmlTag.INPUT && role == Role.BUTTON) {
      return ControlSemantics.inputType(tag.attributes()).equals("image")
          ? "Add an alt attribute saying what the button does."
          : "Add a value attribute with the button's text.";
    }
    if (isField(tag)) {
      return "Wrap the field with Field.of(...), associate a <label> with it, or add"
          + " .ariaLabel(...).";
    }
    return "Add .ariaLabel(...) or .ariaLabelledBy(...)"
        + (role != null && NAMED_FROM_CONTENT.contains(role) ? ", or readable content" : "")
        + ".";
  }

  // --- Declared roles ---

  private void checkDeclaredRole(Tag<?> tag, Role role) {
    var attrs = tag.attributes();

    for (var name : attrs.keySet()) {
      if (name.startsWith("aria-")
          && !GLOBAL_ARIA.contains(name)
          && !specificAria(role).contains(name)) {
        state.report(
            tag.location(),
            "aria-attribute-not-allowed",
            describe(tag) + " does not support " + name,
            "Remove " + name + ", or use a role that supports it.");
      }
    }

    var implicit = implicitRole(tag);
    for (var required : requiredAria(role)) {
      // A native element whose own role requires the state already exposes it.
      var exposedNatively = implicit != null && requiredAria(implicit).contains(required);
      if (!attrs.containsKey(required) && !exposedNatively) {
        state.report(
            tag.location(),
            "role-required-attribute",
            describe(tag) + " must declare " + required,
            "Declare "
                + required
                + " with its typed aria method, or use a native element that exposes it.");
      }
    }

    if (role == Role.DOC_ENDNOTES) {
      // ARIA in HTML and DPUB-ARIA 1.1 distinguish the collection from a single footnote.
      if (tag.tag() == HtmlTag.ASIDE || tag.tag() == HtmlTag.OL || tag.tag() == HtmlTag.UL) {
        state.report(
            tag.location(),
            "endnotes-container",
            describe(tag) + " cannot represent the endnotes collection",
            "Place doc-endnotes on a section around the list.");
      }
      if (ownsAny(tag.children(), Set.of(Role.DOC_FOOTNOTE))) {
        state.report(
            tag.location(),
            "footnote-in-endnotes",
            "The endnotes collection contains an explicit doc-footnote",
            "Keep each endnote as a list item and remove the doc-footnote role.");
      }
    }

    var children = requiredChildren(role);
    if (!children.isEmpty() && !ownsAny(tag.children(), children)) {
      state.report(
          tag.location(),
          "role-required-children",
          describe(tag)
              + " must contain at least one element with role "
              + children.stream().map(Role::wireValue).sorted().toList(),
          "Add the required child elements, or choose a role that does not require them.");
    }
  }

  private static String describe(Tag<?> tag) {
    var declared = tag.attributes().get("role");
    return "<"
        + tag.tag().tagName()
        + ">"
        + (declared == null ? "" : " with role=\"" + declared + "\"");
  }

  /// Whether `tag` has an accessible name from an author label, native label, or content. A
  /// placeholder is no name: it disappears as soon as the field has a value.
  private boolean hasName(Tag<?> tag, @Nullable Role role, Context context) {
    if (ViewValidation.hasAuthorName(tag)) {
      return true;
    }
    var attrs = tag.attributes();
    return switch (tag.tag()) {
      case HtmlTag.IMG -> ViewValidation.isNonBlank(attrs.get("alt"));
      case HtmlTag.INPUT, HtmlTag.SELECT, HtmlTag.TEXTAREA -> {
        var id = attrs.get("id");
        yield context.labelled()
            || (id != null && state.labelledControlIds.contains(id))
            || (tag.tag() == HtmlTag.INPUT && isNamedButton(attrs));
      }
      default ->
          role != null
              && NAMED_FROM_CONTENT.contains(role)
              && ViewValidation.containsReadableText(tag.children());
    };
  }

  /// Whether an `<input>` is a button with text of its own. A submit or reset button without a
  /// `value` shows the browser's default text.
  private static boolean isNamedButton(Map<String, String> attrs) {
    var value = attrs.get("value");
    return switch (ControlSemantics.inputType(attrs)) {
      case "submit", "reset" -> value == null || !value.isBlank();
      case "button" -> ViewValidation.isNonBlank(value);
      case "image" -> ViewValidation.isNonBlank(attrs.get("alt"));
      default -> false;
    };
  }

  private static boolean ownsAny(List<? extends LinkedNode<?>> children, Set<Role> roles) {
    for (var child : children) {
      var owns =
          switch (child) {
            case Text<?> _, LinkedNode.Special<?> _ -> false;
            case LinkedNode.Group<?> group -> ownsAny(group.children(), roles);
            case Tag<?> tag -> {
              var role = explicitRole(tag);
              if (role == null) {
                role = implicitRole(tag);
              }
              yield (role != null && roles.contains(role)) || ownsAny(tag.children(), roles);
            }
          };
      if (owns) {
        return true;
      }
    }
    return false;
  }

  // --- Roles, explicit and implicit ---

  private static Set<Role> requiredChildren(Role role) {
    return switch (role) {
      case DOC_ENDNOTES -> EnumSet.of(Role.LIST);
      case LIST -> EnumSet.of(Role.LISTITEM);
      case TABLIST -> EnumSet.of(Role.TAB);
      case LISTBOX -> EnumSet.of(Role.OPTION);
      case MENU, MENUBAR -> EnumSet.of(Role.MENUITEM, Role.MENUITEMCHECKBOX, Role.MENUITEMRADIO);
      case RADIOGROUP -> EnumSet.of(Role.RADIO);
      case TREE -> EnumSet.of(Role.TREEITEM);
      default -> Set.of();
    };
  }

  private static Set<String> requiredAria(Role role) {
    return switch (role) {
      case CHECKBOX, SWITCH, RADIO, MENUITEMCHECKBOX, MENUITEMRADIO -> Set.of("aria-checked");
      case HEADING -> Set.of("aria-level");
      case SLIDER, SPINBUTTON -> Set.of("aria-valuenow");
      case TAB, OPTION -> Set.of("aria-selected");
      default -> Set.of();
    };
  }

  /// The `aria-*` attributes `role` supports beyond `GLOBAL_ARIA`.
  private static Set<String> specificAria(Role role) {
    return switch (role) {
      case CHECKBOX, SWITCH -> Set.of("aria-checked", "aria-readonly", "aria-required");
      case MENUITEMCHECKBOX, MENUITEMRADIO ->
          Set.of("aria-checked", "aria-expanded", "aria-posinset", "aria-setsize");
      case RADIO -> Set.of("aria-checked", "aria-posinset", "aria-setsize");
      case BUTTON -> Set.of("aria-expanded", "aria-pressed");
      case LINK, DOC_BACKLINK, DOC_NOTEREF -> Set.of("aria-expanded");
      case COMBOBOX ->
          Set.of(
              "aria-activedescendant",
              "aria-autocomplete",
              "aria-expanded",
              "aria-readonly",
              "aria-required");
      case LISTBOX ->
          Set.of(
              "aria-activedescendant",
              "aria-expanded",
              "aria-multiselectable",
              "aria-orientation",
              "aria-readonly",
              "aria-required");
      case OPTION -> Set.of("aria-checked", "aria-posinset", "aria-selected", "aria-setsize");
      case TAB -> Set.of("aria-expanded", "aria-posinset", "aria-selected", "aria-setsize");
      case TABLIST ->
          Set.of("aria-activedescendant", "aria-multiselectable", "aria-orientation", "aria-level");
      case MENU, MENUBAR -> Set.of("aria-activedescendant", "aria-expanded", "aria-orientation");
      case MENUITEM -> Set.of("aria-expanded", "aria-posinset", "aria-setsize");
      case SLIDER ->
          Set.of(
              "aria-orientation",
              "aria-readonly",
              "aria-valuemax",
              "aria-valuemin",
              "aria-valuenow",
              "aria-valuetext");
      case SPINBUTTON ->
          Set.of(
              "aria-activedescendant",
              "aria-readonly",
              "aria-required",
              "aria-valuemax",
              "aria-valuemin",
              "aria-valuenow",
              "aria-valuetext");
      case PROGRESSBAR ->
          Set.of("aria-valuemax", "aria-valuemin", "aria-valuenow", "aria-valuetext");
      case TEXTBOX, SEARCHBOX ->
          Set.of(
              "aria-activedescendant",
              "aria-autocomplete",
              "aria-multiline",
              "aria-placeholder",
              "aria-readonly",
              "aria-required");
      case HEADING -> Set.of("aria-level");
      case DIALOG, ALERTDIALOG -> Set.of("aria-modal");
      case TREE ->
          Set.of(
              "aria-activedescendant", "aria-multiselectable", "aria-orientation", "aria-required");
      case TREEITEM ->
          Set.of(
              "aria-checked",
              "aria-expanded",
              "aria-level",
              "aria-posinset",
              "aria-selected",
              "aria-setsize");
      case LISTITEM -> Set.of("aria-level", "aria-posinset", "aria-setsize");
      case ARTICLE -> Set.of("aria-posinset", "aria-setsize");
      case GROUP, RADIOGROUP -> Set.of("aria-activedescendant", "aria-readonly", "aria-required");
      case SEPARATOR ->
          Set.of(
              "aria-orientation",
              "aria-valuemax",
              "aria-valuemin",
              "aria-valuenow",
              "aria-valuetext");
      case TABLE -> Set.of("aria-colcount", "aria-rowcount");
      default -> Set.of();
    };
  }

  private static @Nullable Role explicitRole(Tag<?> tag) {
    var declared = tag.attributes().get("role");
    return declared == null ? null : ROLES_BY_WIRE.get(declared);
  }

  /// Implicit role of a native element, for elements whose semantics are unconditional.
  private static @Nullable Role implicitRole(Tag<?> tag) {
    var attrs = tag.attributes();
    return switch (tag.tag()) {
      case HtmlTag.MAIN -> Role.MAIN;
      case HtmlTag.NAV -> Role.NAVIGATION;
      case HtmlTag.ASIDE -> Role.COMPLEMENTARY;
      case HtmlTag.SEARCH -> Role.SEARCH;
      case HtmlTag.DIALOG -> Role.DIALOG;
      case HtmlTag.UL, HtmlTag.OL -> Role.LIST;
      case HtmlTag.LI -> Role.LISTITEM;
      case HtmlTag.H1, HtmlTag.H2, HtmlTag.H3, HtmlTag.H4, HtmlTag.H5, HtmlTag.H6 -> Role.HEADING;
      case HtmlTag.BUTTON -> Role.BUTTON;
      case HtmlTag.A -> attrs.containsKey("href") ? Role.LINK : null;
      case HtmlTag.IMG -> "".equals(attrs.get("alt")) ? Role.PRESENTATION : Role.IMG;
      case HtmlTag.TABLE -> Role.TABLE;
      case HtmlTag.HR -> Role.SEPARATOR;
      case HtmlTag.ARTICLE -> Role.ARTICLE;
      case HtmlTag.OUTPUT -> Role.STATUS;
      case HtmlTag.OPTION -> Role.OPTION;
      case HtmlTag.TEXTAREA -> Role.TEXTBOX;
      case HtmlTag.SELECT -> Role.COMBOBOX;
      case HtmlTag.FORM -> ViewValidation.hasAriaName(tag) ? Role.FORM : null;
      case HtmlTag.SECTION -> ViewValidation.hasAriaName(tag) ? Role.REGION : null;
      case HtmlTag.INPUT ->
          switch (ControlSemantics.inputType(attrs)) {
            case "hidden" -> null;
            case "checkbox" -> Role.CHECKBOX;
            case "radio" -> Role.RADIO;
            case "range" -> Role.SLIDER;
            case "number" -> Role.SPINBUTTON;
            case "search" -> Role.SEARCHBOX;
            case "button", "submit", "reset", "image" -> Role.BUTTON;
            default -> Role.TEXTBOX;
          };
      default -> null;
    };
  }

  // --- Document structure ---

  private void recordStructure(Tag<?> tag, Role role) {
    if (role == Role.MAIN) {
      if (++mainLandmarks == 2) {
        state.report(
            tag.location(),
            "multiple-main",
            "A page has one main landmark; this is a second <" + tag.tag().tagName() + ">",
            "Keep a single <main> (or role=\"main\") per page.");
      }
    } else if (NAMED_LANDMARKS.contains(role)) {
      landmarks.computeIfAbsent(role, _ -> new ArrayList<>()).add(new Landmark(tag, nameKey(tag)));
    } else if (role == Role.HEADING) {
      var level = tag.tag().headingLevel();
      if (level == 0) {
        level = ariaLevel(tag);
      }
      if (level > 0) {
        headings.add(new Heading(tag, level));
      }
    }
  }

  private static int ariaLevel(Tag<?> tag) {
    var declared = tag.attributes().get("aria-level");
    // Only TagElement.ariaLevel writes it, already checked to be 1-6.
    return declared == null ? 0 : Integer.parseInt(declared);
  }

  /// Comparable form of the author-supplied name: label text, or the text of the elements that
  /// label it; `null` when there is none.
  private @Nullable String nameKey(Tag<?> tag) {
    var label = tag.attributes().get("aria-label");
    if (label != null && !label.isBlank()) {
      return label.strip();
    }
    var labelledBy = tag.attributes().get("aria-labelledby");
    if (labelledBy == null || labelledBy.isBlank()) {
      return null;
    }
    var text = new StringBuilder();
    for (var id : labelledBy.strip().split("\\s+")) {
      var target = state.elementsById.get(id);
      if (target != null) {
        text.append(textOf(target)).append(' ');
      }
    }
    var joined = text.toString().strip();
    return joined.isEmpty() ? labelledBy.strip() : joined;
  }

  private static String textOf(LinkedNode<?> node) {
    return switch (node) {
      case Text(var content) -> content;
      case Tag<?> tag -> textOf(tag.children());
      case LinkedNode.Group<?> group -> textOf(group.children());
      default -> "";
    };
  }

  private static String textOf(List<? extends LinkedNode<?>> children) {
    var text = new StringBuilder();
    children.forEach(child -> text.append(textOf(child)));
    return text.toString();
  }

  private void checkLandmarks() {
    for (var entry : landmarks.entrySet()) {
      var group = entry.getValue();
      if (group.size() < 2) {
        continue;
      }
      var seen = new HashSet<String>();
      for (var landmark : group) {
        var name = landmark.name();
        if (name == null) {
          state.report(
              landmark.tag().location(),
              "landmark-name-unique",
              "This page has "
                  + group.size()
                  + " "
                  + entry.getKey().wireValue()
                  + " landmarks, and this one has no accessible name to tell them apart",
              "Give each one a distinct .ariaLabel(...) or .ariaLabelledBy(...).");
        } else if (!seen.add(name)) {
          state.report(
              landmark.tag().location(),
              "landmark-name-unique",
              "Two "
                  + entry.getKey().wireValue()
                  + " landmarks share the accessible name \""
                  + name
                  + "\"",
              "Give each one a distinct accessible name.");
        }
      }
    }
  }

  private void checkHeadings() {
    Heading previous = null;
    for (var heading : headings) {
      if (previous != null && heading.level() > previous.level() + 1) {
        state.report(
            heading.tag().location(),
            EditorialRule.HEADING_LEVEL_SKIP.code(),
            "Heading level jumps from "
                + previous.level()
                + " to "
                + heading.level()
                + " (<"
                + heading.tag().tag().tagName()
                + ">)",
            "Use level "
                + (previous.level() + 1)
                + " here, or add the intermediate heading so the outline has no gaps.");
      }
      previous = heading;
    }
  }

  // --- Focus and labels ---

  private void checkTabIndex(Tag<?> tag) {
    var declared = tag.attributes().get("tabindex");
    if (declared != null && tabIndex(declared) > 0) {
      state.report(
          tag.location(),
          "tabindex-positive",
          "tabindex=\""
              + declared
              + "\" on <"
              + tag.tag().tagName()
              + "> overrides the natural tab order",
          "Use tabindex=\"0\" to make an element focusable, or \"-1\" for scripted focus, and order"
              + " the document instead.");
    }
  }

  /// The declared tab index, or `Integer.MIN_VALUE` when a generic `tabindex` is not an integer.
  private static int tabIndex(String declared) {
    try {
      return Integer.parseInt(declared.strip());
    } catch (NumberFormatException invalid) {
      return Integer.MIN_VALUE;
    }
  }

  /// HTML allows no interactive content inside a link or a button: the parser splits some of it
  /// out, and assistive technology flattens the rest.
  private void checkNesting(Tag<?> tag, Tag<?> control) {
    if (isInteractive(tag) || (tag.tag() == HtmlTag.A && control.tag() == HtmlTag.A)) {
      state.report(
          tag.location(),
          "nested-interactive",
          describe(tag) + " is interactive content inside " + describe(control),
          "Place it beside the outer control, or use non-interactive content such as a <span>.");
    }
  }

  /// Whether HTML counts `tag` as interactive content, or it declares a `tabindex`.
  private static boolean isInteractive(Tag<?> tag) {
    var attrs = tag.attributes();
    if (attrs.containsKey("tabindex")) {
      return true;
    }
    return switch (tag.tag()) {
      case HtmlTag.BUTTON,
          HtmlTag.DETAILS,
          HtmlTag.IFRAME,
          HtmlTag.LABEL,
          HtmlTag.SELECT,
          HtmlTag.TEXTAREA ->
          true;
      case HtmlTag.A -> attrs.containsKey("href");
      case HtmlTag.AUDIO, HtmlTag.VIDEO -> attrs.containsKey("controls");
      case HtmlTag.IMG -> attrs.containsKey("usemap");
      case HtmlTag.INPUT -> !ControlSemantics.inputType(attrs).equals("hidden");
      default -> false;
    };
  }

  private void checkLabelTarget(Tag<?> label) {
    var targetId = label.attributes().get("for");
    var target = targetId == null ? null : state.elementsById.get(targetId);
    if (target != null && !isLabelable(target)) {
      state.report(
          label.location(),
          "label-target",
          "<label for=\""
              + targetId
              + "\"> points at <"
              + target.tag().tagName()
              + ">, which a label cannot name",
          "Point the label at an <input>, <select>, <textarea>, <button>, or <output>, or use"
              + " aria-labelledby on the element instead.");
    }
  }

  private static boolean isLabelable(Tag<?> tag) {
    return switch (tag.tag()) {
      case HtmlTag.BUTTON, HtmlTag.SELECT, HtmlTag.TEXTAREA, HtmlTag.OUTPUT -> true;
      case HtmlTag.INPUT -> !ControlSemantics.inputType(tag.attributes()).equals("hidden");
      default -> false;
    };
  }

  private void checkHiddenFocus(Tag<?> hidden) {
    var focusable = firstFocusable(hidden);
    if (focusable != null) {
      state.report(
          hidden.location(),
          "aria-hidden-focusable",
          "<"
              + hidden.tag().tagName()
              + " aria-hidden=\"true\"> contains a focusable <"
              + focusable.tag().tagName()
              + ">, which keyboard users can still reach",
          "Remove aria-hidden, take the control out of the tab order with tabindex=\"-1\", or"
              + " disable it.");
    }
  }

  private static @Nullable Tag<?> firstFocusable(Tag<?> tag) {
    if (isFocusable(tag)) {
      return tag;
    }
    return firstFocusable(tag.children());
  }

  private static @Nullable Tag<?> firstFocusable(List<? extends LinkedNode<?>> children) {
    for (var child : children) {
      if (child instanceof LinkedNode.Group<?> group) {
        var found = firstFocusable(group.children());
        if (found != null) {
          return found;
        }
      } else if (child instanceof Tag<?> nested && nested.tag() != HtmlTag.DIALOG) {
        var found = firstFocusable(nested);
        if (found != null) {
          return found;
        }
      }
    }
    return null;
  }

  private static boolean isFocusable(Tag<?> tag) {
    var attrs = tag.attributes();
    if (attrs.containsKey("disabled")) {
      return false;
    }
    var declared = attrs.get("tabindex");
    if (declared != null) {
      return tabIndex(declared) >= 0;
    }
    return switch (tag.tag()) {
      case HtmlTag.A -> attrs.containsKey("href");
      case HtmlTag.BUTTON, HtmlTag.SELECT, HtmlTag.TEXTAREA, HtmlTag.SUMMARY -> true;
      case HtmlTag.INPUT -> !ControlSemantics.inputType(attrs).equals("hidden");
      default -> false;
    };
  }
}
