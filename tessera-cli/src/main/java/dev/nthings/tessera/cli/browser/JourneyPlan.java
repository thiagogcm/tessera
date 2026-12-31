package dev.nthings.tessera.cli.browser;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/// A small ordered language. Reject unrecognized keys before starting a browser, even on later
/// steps.
public record JourneyPlan(
    int width,
    int height,
    double density,
    Preferences preferences,
    int timeoutMs,
    List<Step> steps) {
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

  /// The choices of each display preference a plan can set.
  public static final Map<String, List<String>> PREFERENCES = choices();

  private static Map<String, List<String>> choices() {
    var choices = new LinkedHashMap<String, List<String>>();
    choices.put("scheme", List.of("light", "dark"));
    choices.put("motion", List.of("reduce", "no-preference"));
    choices.put("forcedColors", List.of("none", "active"));
    return Collections.unmodifiableMap(choices);
  }

  private static final List<String> SETTINGS =
      List.of("width", "height", "density", "timeoutMs", "steps");

  enum Action {
    FOCUS("focus", "selector"),
    PRESS("press", "key"),
    ACTIVATE("activate", "selector"),
    FILL("fill", "selector", "value"),
    SELECT("select", "selector", "value"),
    DRAG("drag", "selector", "to"),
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
    final String id;
    final List<String> fields;

    Action(String id, String... fields) {
      this.id = id;
      this.fields = List.of(fields);
    }

    static Action parse(String id) {
      return Arrays.stream(values())
          .filter(a -> a.id.equals(id))
          .findFirst()
          .orElseThrow(() -> new Invalid("Unknown action"));
    }
  }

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

  record Step(
      Action action,
      Map<String, String> arguments,
      Preferences preferences,
      List<String> properties) {
    String get(String name) {
      return arguments.getOrDefault(name, "");
    }

    int status() {
      return Integer.parseInt(get("status"));
    }
  }

  record Preferences(String scheme, String motion, String forcedColors) {
    Preferences apply(JsonObject data) {
      return new Preferences(
          choice(data, "scheme", scheme),
          choice(data, "motion", motion),
          choice(data, "forcedColors", forcedColors));
    }
  }

  /// A rule of the language that a plan breaks. The message never quotes the plan.
  private static final class Invalid extends RuntimeException {
    private static final long serialVersionUID = 1L;

    Invalid(String message) {
      super(message);
    }
  }

  private static String choice(JsonObject object, String field, String fallback) {
    if (!object.has(field)) {
      return fallback;
    }
    var value = string(object.get(field));
    if (!PREFERENCES.get(field).contains(value)) {
      throw new Invalid("Invalid " + field);
    }
    return value;
  }

  private static String string(JsonElement value) {
    if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) {
      throw new Invalid("Expected text");
    }
    return value.getAsString();
  }

  private static int number(JsonObject data, String field, int fallback, int min, int max) {
    if (!data.has(field)) {
      return fallback;
    }
    var value = data.getAsJsonPrimitive(field);
    if (!value.isNumber()) {
      throw new Invalid("Expected a number");
    }
    var n = value.getAsBigDecimal().intValueExact();
    if (n < min || n > max) {
      throw new Invalid("Value out of range");
    }
    return n;
  }

  private static List<String> properties(JsonElement input) {
    var names = input.getAsJsonArray();
    if (names.isEmpty() || names.size() > PROPERTIES.size()) {
      throw new Invalid("Choose checkpoint properties");
    }
    var result = new ArrayList<String>();
    for (var item : names) {
      var name = string(item);
      if (!PROPERTIES.contains(name) || result.contains(name)) {
        throw new Invalid("Unknown or duplicate property");
      }
      result.add(name);
    }
    return List.copyOf(result);
  }

  static JourneyPlan read(Path file) throws IOException {
    int index = 0;
    try {
      var object = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
      if (!object.keySet().stream()
          .allMatch(key -> SETTINGS.contains(key) || PREFERENCES.containsKey(key))) {
        throw new Invalid("Unknown plan field");
      }
      var width = number(object, "width", 1440, 1, 8192);
      var height = number(object, "height", 900, 1, 8192);
      var timeout = number(object, "timeoutMs", 10000, 1, 30000);
      if (object.has("density") && !object.getAsJsonPrimitive("density").isNumber()) {
        throw new Invalid("Expected numeric density");
      }
      var density = object.has("density") ? object.getAsJsonPrimitive("density").getAsDouble() : 1;
      if (!(density >= 0.5 && density <= 4) || width * height * density * density > 64000000) {
        throw new Invalid("Invalid pixel density");
      }
      var current = new Preferences("light", "reduce", "none").apply(object);
      var initial = current;
      var steps = new ArrayList<Step>();
      var checkpoints = new HashMap<String, Step>();
      var input = object.getAsJsonArray("steps");
      if (input.isEmpty() || input.size() > 128) {
        throw new Invalid("Choose 1 to 128 steps");
      }
      for (var raw : input) {
        index++;
        var step = raw.getAsJsonObject();
        var action = Action.parse(string(step.get("action")));
        var values = new LinkedHashMap<String, String>();
        List<String> properties = List.of();
        if (action == Action.PREFERENCES) {
          if (step.size() == 1
              || !step.keySet().stream()
                  .allMatch(key -> key.equals("action") || PREFERENCES.containsKey(key))) {
            throw new Invalid("Unknown preference");
          }
          current = current.apply(step);
        } else {
          if (step.size() != 1 + action.fields.size()) {
            throw new Invalid("Wrong arguments");
          }
          for (var field : action.fields) {
            var name =
                field.equals("resource|path")
                    ? (step.has("resource") ? "resource" : "path")
                    : field;
            if (!step.has(name)) {
              throw new Invalid("Missing " + name);
            }
            if (name.equals("properties")) {
              properties = properties(step.get(name));
              continue;
            }
            var value =
                name.equals("status")
                    ? Integer.toString(
                        number(step, "status", 0, action == Action.FAIL_ONCE ? 400 : 100, 599))
                    : string(step.get(name));
            if (value.isBlank() && !name.equals("value")) {
              throw new Invalid("Empty " + name);
            }
            if (name.equals("path")) {
              validatePath(value);
            }
            if (name.equals("state") && !STATES.contains(value)) {
              throw new Invalid("Unknown state");
            }
            if (name.equals("role") && !AccessibilityReport.ROLES.contains(value)) {
              throw new Invalid("Unknown role");
            }
            values.put(name, value);
          }
        }
        var parsed = new Step(action, Map.copyOf(values), current, properties);
        var name = parsed.get("name");
        if (action == Action.CHECKPOINT) {
          if (!name.matches("[a-zA-Z][a-zA-Z0-9_-]{0,63}")
              || checkpoints.put(name, parsed) != null) {
            throw new Invalid("Invalid or duplicate checkpoint");
          }
        } else if (action == Action.COMPARE) {
          // Bind the selector and property set during validation. A comparison cannot silently
          // switch targets or omit one of the requested checks.
          var saved = checkpoints.get(name);
          if (saved == null) {
            throw new Invalid("Unknown checkpoint");
          }
          parsed = new Step(action, saved.arguments(), current, saved.properties());
        }
        steps.add(parsed);
      }
      return new JourneyPlan(width, height, density, initial, timeout, List.copyOf(steps));
    } catch (RuntimeException invalid) {
      throw new IllegalArgumentException(
          "Invalid journey "
              + (index == 0 ? "environment or steps" : "step " + index)
              + ". "
              + (invalid instanceof Invalid ? invalid.getMessage() + ". " : "")
              + "Check tessera api journey.",
          invalid);
    }
  }

  private static void validatePath(String path) {
    var uri = URI.create(path);
    if (!path.startsWith("/")
        || path.startsWith("//")
        || !path.equals(uri.getRawPath())
        || !uri.normalize().equals(uri)) {
      throw new Invalid("Expected a local resource path");
    }
  }
}
