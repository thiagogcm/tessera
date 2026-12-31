package dev.nthings.tessera.internal.engine;

import dev.nthings.tessera.core.CustomElement;
import dev.nthings.tessera.core.HtmlTag;
import dev.nthings.tessera.core.InputType;
import dev.nthings.tessera.core.Role;
import dev.nthings.tessera.diagnostic.EditorialRule;
import dev.nthings.tessera.internal.engine.LinkedNode.Tag;
import dev.nthings.tessera.internal.engine.LinkedNode.Text;
import dev.nthings.tessera.internal.engine.RoleRules.Naming;
import java.util.ArrayList;
import java.util.EnumMap;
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

  private final ViewValidation state;
  private final Map<Role, List<Landmark>> landmarks = new EnumMap<>(Role.class);
  private final List<Heading> headings = new ArrayList<>();
  private int mainLandmarks;

  private AccessibilityRules(ViewValidation state) {
    this.state = state;
  }

  private record Landmark(Tag<?> tag, @Nullable String name) {}

  private record Heading(Tag<?> tag, int level) {}

  /// Checks the body of a document or mounted root; `<head>` content has no accessibility tree.
  /// Only a whole document has a landmark and heading structure to check.
  static void check(List<? extends LinkedNode<?>> body, ViewValidation state) {
    var rules = new AccessibilityRules(state);
    rules.visit(body, Context.ROOT);
    if (state.document) {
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
    var role = role(tag);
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
    if (role != null && state.document && !context.within(tag).detached()) {
      recordStructure(tag, role);
    }
  }

  /// Whether `tag` must have an accessible name. `role` is the `explicit` one, or else the native
  /// one. A native `<img>` has a rule of its own, and an `<option>` is named by its select.
  private static boolean needsName(Tag<?> tag, @Nullable Role explicit, @Nullable Role role) {
    if (tag.tag() == HtmlTag.IFRAME) {
      // A frame has no native role, but is announced unless it is declared presentational.
      return explicit != Role.NONE && explicit != Role.PRESENTATION;
    }
    return role != null
        && RoleRules.of(role).naming() != Naming.OPTIONAL
        && (explicit != null || (tag.tag() != HtmlTag.IMG && tag.tag() != HtmlTag.OPTION));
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
      return ControlSemantics.inputType(tag.attributes()) == InputType.IMAGE
          ? "Add an alt attribute saying what the button does."
          : "Add a value attribute with the button's text.";
    }
    if (isField(tag)) {
      return "Wrap the field with Field.of(...), associate a <label> with it, or add"
          + " .ariaLabel(...).";
    }
    return "Add .ariaLabel(...) or .ariaLabelledBy(...)"
        + (isNamedByContent(role) ? ", or readable content" : "")
        + ".";
  }

  private static boolean isNamedByContent(@Nullable Role role) {
    return role != null && RoleRules.of(role).naming() == Naming.AUTHOR_OR_CONTENT;
  }

  // --- Declared roles ---

  private void checkDeclaredRole(Tag<?> tag, Role role) {
    var attrs = tag.attributes();
    var rules = RoleRules.of(role);

    for (var name : attrs.keySet()) {
      if (name.startsWith("aria-") && !rules.supports(name)) {
        state.report(
            tag.location(),
            "aria-attribute-not-allowed",
            describe(tag) + " does not support " + name,
            "Remove " + name + ", or use a role that supports it.");
      }
    }

    var implicit = implicitRole(tag);
    for (var required : rules.requiredAria()) {
      // A native element whose own role requires the state already exposes it.
      var exposedNatively =
          implicit != null && RoleRules.of(implicit).requiredAria().contains(required);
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

    var children = rules.requiredChildren();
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
    if (tag.tag() == HtmlTag.IMG) {
      return ViewValidation.isNonBlank(attrs.get("alt"));
    }
    if (isField(tag)) {
      var id = attrs.get("id");
      return context.labelled()
          || (id != null && state.labelledControlIds.contains(id))
          || (tag.tag() == HtmlTag.INPUT && isNamedButton(attrs));
    }
    return isNamedByContent(role) && ViewValidation.containsReadableText(tag.children());
  }

  /// Whether an `<input>` is a button with text of its own. A submit or reset button without a
  /// `value` shows the browser's default text.
  private static boolean isNamedButton(Map<String, String> attrs) {
    var value = attrs.get("value");
    return switch (ControlSemantics.inputType(attrs)) {
      case SUBMIT, RESET -> value == null || !value.isBlank();
      case BUTTON -> ViewValidation.isNonBlank(value);
      case IMAGE -> ViewValidation.isNonBlank(attrs.get("alt"));
      default -> false;
    };
  }

  private static boolean ownsAny(List<? extends LinkedNode<?>> children, Set<Role> roles) {
    return children.stream()
        .flatMap(LinkedNode::tags)
        .anyMatch(tag -> {
          var role = role(tag);
          return role != null && roles.contains(role);
        });
  }

  // --- Roles, explicit and implicit ---

  /// The declared role of `tag`, or else its native one.
  private static @Nullable Role role(Tag<?> tag) {
    var explicit = explicitRole(tag);
    return explicit != null ? explicit : implicitRole(tag);
  }

  private static @Nullable Role explicitRole(Tag<?> tag) {
    var declared = tag.attributes().get("role");
    return declared == null ? null : ROLES_BY_WIRE.get(declared);
  }

  /// Implicit role of a native element, for elements whose semantics are unconditional.
  private static @Nullable Role implicitRole(Tag<?> tag) {
    if (!(tag.tag() instanceof HtmlTag html)) {
      return null;
    }
    var attrs = tag.attributes();
    return switch (html) {
      case MAIN -> Role.MAIN;
      case NAV -> Role.NAVIGATION;
      case ASIDE -> Role.COMPLEMENTARY;
      case SEARCH -> Role.SEARCH;
      case DIALOG -> Role.DIALOG;
      case UL, OL -> Role.LIST;
      case LI -> Role.LISTITEM;
      case H1, H2, H3, H4, H5, H6 -> Role.HEADING;
      case BUTTON -> Role.BUTTON;
      case A -> attrs.containsKey("href") ? Role.LINK : null;
      case IMG -> "".equals(attrs.get("alt")) ? Role.PRESENTATION : Role.IMG;
      case TABLE -> Role.TABLE;
      case HR -> Role.SEPARATOR;
      case ARTICLE -> Role.ARTICLE;
      case OUTPUT -> Role.STATUS;
      case OPTION -> Role.OPTION;
      case TEXTAREA -> Role.TEXTBOX;
      case SELECT -> Role.COMBOBOX;
      case FORM -> ViewValidation.hasAriaName(tag) ? Role.FORM : null;
      case SECTION -> ViewValidation.hasAriaName(tag) ? Role.REGION : null;
      case INPUT ->
          switch (ControlSemantics.inputType(attrs)) {
            case HIDDEN -> null;
            case CHECKBOX -> Role.CHECKBOX;
            case RADIO -> Role.RADIO;
            case RANGE -> Role.SLIDER;
            case NUMBER -> Role.SPINBUTTON;
            case SEARCH -> Role.SEARCHBOX;
            case BUTTON, SUBMIT, RESET, IMAGE -> Role.BUTTON;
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
    } else if (RoleRules.of(role).namedLandmark()) {
      landmarks.computeIfAbsent(role, _ -> new ArrayList<>()).add(new Landmark(tag, nameKey(tag)));
    } else if (role == Role.HEADING) {
      var level = headingLevel(tag);
      if (level > 0) {
        headings.add(new Heading(tag, level));
      }
    }
  }

  /// The exposed level of a heading, where `aria-level` overrides the native one, or 0 if unknown.
  private static int headingLevel(Tag<?> tag) {
    var declared = tag.attributes().get("aria-level");
    // Only TagElement.ariaLevel writes it, already checked to be 1-6.
    return declared == null ? tag.tag().headingLevel() : Integer.parseInt(declared);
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
    if (!(tag.tag() instanceof HtmlTag html)) {
      return false;
    }
    return switch (html) {
      case BUTTON, DETAILS, IFRAME, LABEL, SELECT, TEXTAREA -> true;
      case A -> attrs.containsKey("href");
      case AUDIO, VIDEO -> attrs.containsKey("controls");
      case IMG -> attrs.containsKey("usemap");
      case INPUT -> ControlSemantics.inputType(attrs) != InputType.HIDDEN;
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
    if (!(tag.tag() instanceof HtmlTag html)) {
      // A label can name a form-associated custom element, which only its script tells apart.
      return tag.tag() instanceof CustomElement;
    }
    return switch (html) {
      case BUTTON, SELECT, TEXTAREA, OUTPUT -> true;
      case INPUT -> ControlSemantics.inputType(tag.attributes()) != InputType.HIDDEN;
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
    if (!(tag.tag() instanceof HtmlTag html)) {
      return false;
    }
    return switch (html) {
      case A -> attrs.containsKey("href");
      case BUTTON, SELECT, TEXTAREA, SUMMARY -> true;
      case INPUT -> ControlSemantics.inputType(attrs) != InputType.HIDDEN;
      default -> false;
    };
  }
}
