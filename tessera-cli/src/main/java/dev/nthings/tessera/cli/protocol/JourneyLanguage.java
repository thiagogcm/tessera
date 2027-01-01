package dev.nthings.tessera.cli.protocol;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/// The words of a journey plan. The command process documents them and the worker process parses
/// and runs them.
public final class JourneyLanguage {
  private JourneyLanguage() {}

  /// The states of an element that `waitState` compares.
  public static final List<String> STATES =
      List.of(
          "expanded",
          "pressed",
          "checked",
          "selected",
          "disabled",
          "current",
          "sort",
          "busy",
          "open",
          "focused",
          "focusVisible",
          "scrolled",
          "inViewport");

  /// The pointers that `pointerDown` presses. Playwright can hold down a touch only in Chromium.
  public static final List<String> POINTERS = List.of("mouse", "touch");

  /// The properties of an element that a checkpoint saves.
  public static final List<String> PROPERTIES =
      List.of(
          "value",
          "selection",
          "focused",
          "selected",
          "checked",
          "current",
          "scroll",
          "pageScroll");

  /// The accessible roles that `waitAccessible` expects.
  public static final List<String> ROLES =
      List.of(
          "alert",
          "alertdialog",
          "application",
          "article",
          "banner",
          "blockquote",
          "button",
          "caption",
          "cell",
          "checkbox",
          "code",
          "columnheader",
          "combobox",
          "complementary",
          "contentinfo",
          "definition",
          "deletion",
          "dialog",
          "directory",
          "document",
          "emphasis",
          "feed",
          "figure",
          "form",
          "generic",
          "grid",
          "gridcell",
          "group",
          "heading",
          "img",
          "insertion",
          "link",
          "list",
          "listbox",
          "listitem",
          "log",
          "main",
          "marquee",
          "math",
          "meter",
          "menu",
          "menubar",
          "menuitem",
          "menuitemcheckbox",
          "menuitemradio",
          "navigation",
          "none",
          "note",
          "option",
          "paragraph",
          "presentation",
          "progressbar",
          "radio",
          "radiogroup",
          "region",
          "row",
          "rowgroup",
          "rowheader",
          "scrollbar",
          "search",
          "searchbox",
          "separator",
          "slider",
          "spinbutton",
          "status",
          "strong",
          "subscript",
          "superscript",
          "switch",
          "tab",
          "table",
          "tablist",
          "tabpanel",
          "term",
          "textbox",
          "time",
          "timer",
          "toolbar",
          "tooltip",
          "tree",
          "treegrid",
          "treeitem");

  /// The choices of each display preference a plan can set.
  public static final Map<String, List<String>> PREFERENCES = choices();

  private static Map<String, List<String>> choices() {
    var choices = new LinkedHashMap<String, List<String>>();
    choices.put("scheme", List.of("light", "dark"));
    choices.put("motion", List.of("reduce", "no-preference"));
    choices.put("forcedColors", List.of("none", "active"));
    return Collections.unmodifiableMap(choices);
  }

  /// A step of a plan and the arguments it takes. `|` separates alternatives.
  public enum Action {
    FOCUS("focus", "selector"),
    PRESS("press", "key"),
    ACTIVATE("activate", "selector"),
    FILL("fill", "selector", "value"),
    SELECT("select", "selector", "value"),
    DRAG("drag", "selector", "to"),
    POINTER_DOWN("pointerDown", "selector", "pointer"),
    POINTER_MOVE("pointerMove", "selector"),
    POINTER_UP("pointerUp"),
    POINTER_CANCEL("pointerCancel"),
    VIEWPORT("viewport", "width", "height"),
    RELOAD("reload"),
    WAIT_VISIBLE("waitVisible", "selector"),
    WAIT_ACCESSIBLE("waitAccessible", "selector", "role", "name"),
    WAIT_DECODED("waitDecoded", "selector"),
    WAIT_ENABLED("waitEnabled", "selector"),
    WAIT_TEXT("waitText", "selector", "text"),
    WAIT_STATE("waitState", "selector", "state", "value"),
    WAIT_REQUEST("waitRequest", "resource|path", "status"),
    FAIL_ONCE("failOnce", "resource|path", "status"),
    PREFERENCES("preferences"),
    REVEAL("reveal", "selector"),
    MEASURE("measure", "selector"),
    CHECKPOINT("checkpoint", "name", "selector", "properties"),
    COMPARE("compare", "name");

    private final String id;
    private final List<String> fields;

    Action(String id, String... fields) {
      this.id = id;
      this.fields = List.of(fields);
    }

    public String id() {
      return id;
    }

    public List<String> fields() {
      return fields;
    }

    public static Optional<Action> named(String id) {
      return Arrays.stream(values()).filter(action -> action.id.equals(id)).findFirst();
    }
  }

  /// Every action with its arguments, as the reference lists them. A trailing `?` marks an optional
  /// one.
  public static Map<String, List<String>> actions() {
    var result = new LinkedHashMap<String, List<String>>();
    for (var action : Action.values()) {
      result.put(
          action.id,
          action == Action.PREFERENCES
              ? PREFERENCES.keySet().stream().map(name -> name + "?").toList()
              : action.fields);
    }
    return result;
  }
}
