package dev.nthings.tessera.cli.worker;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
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
    WAIT_REQUEST("waitRequest", "path", "status"),
    FAIL_ONCE("failOnce", "path", "status"),
    PREFERENCES("preferences"),
    REVEAL("reveal", "selector"),
    MEASURE("measure", "selector");
    final String id;
    final List<String> fields;

    Action(String id, String... fields) {
      this.id = id;
      this.fields = List.of(fields);
    }

    static Action parse(String id) {
      return Arrays.stream(values()).filter(a -> a.id.equals(id)).findFirst().orElseThrow();
    }
  }

  public static Map<String, List<String>> actions() {
    var result = new LinkedHashMap<String, List<String>>();
    for (var action : Action.values()) {
      result.put(
          action.id,
          action == Action.PREFERENCES
              ? List.of("scheme?", "motion?", "forcedColors?")
              : action.fields);
    }
    return result;
  }

  record Step(Action action, Map<String, String> arguments, Preferences preferences) {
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
          choice(data, "scheme", scheme, "light", "dark"),
          choice(data, "motion", motion, "reduce", "no-preference"),
          choice(data, "forcedColors", forcedColors, "none", "active"));
    }
  }

  private static String choice(
      JsonObject object, String field, String fallback, String... choices) {
    if (!object.has(field)) {
      return fallback;
    }
    var value = string(object.get(field));
    if (!List.of(choices).contains(value)) {
      throw new IllegalArgumentException("Invalid " + field);
    }
    return value;
  }

  private static String string(JsonElement value) {
    if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) {
      throw new IllegalArgumentException("Expected text");
    }
    return value.getAsString();
  }

  private static int number(JsonObject data, String field, int fallback, int min, int max) {
    if (!data.has(field)) {
      return fallback;
    }
    var value = data.getAsJsonPrimitive(field);
    if (!value.isNumber()) {
      throw new IllegalArgumentException("Expected a number");
    }
    var n = value.getAsBigDecimal().intValueExact();
    if (n < min || n > max) {
      throw new IllegalArgumentException("Value out of range");
    }
    return n;
  }

  static JourneyPlan read(Path file) throws IOException {
    int index = 0;
    try {
      var object = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
      if (!List.of(
              "width",
              "height",
              "density",
              "scheme",
              "motion",
              "forcedColors",
              "timeoutMs",
              "steps")
          .containsAll(object.keySet())) {
        throw new IllegalArgumentException("Unknown plan field");
      }
      var width = number(object, "width", 1440, 1, 8192);
      var height = number(object, "height", 900, 1, 8192);
      var timeout = number(object, "timeoutMs", 10000, 1, 30000);
      if (object.has("density") && !object.getAsJsonPrimitive("density").isNumber()) {
        throw new IllegalArgumentException("Expected numeric density");
      }
      var density = object.has("density") ? object.getAsJsonPrimitive("density").getAsDouble() : 1;
      if (!(density >= 0.5 && density <= 4) || width * height * density * density > 64000000) {
        throw new IllegalArgumentException("Invalid pixel density");
      }
      var current = new Preferences("light", "reduce", "none").apply(object);
      var initial = current;
      var steps = new ArrayList<Step>();
      var input = object.getAsJsonArray("steps");
      if (input.isEmpty() || input.size() > 128) {
        throw new IllegalArgumentException("Choose 1 to 128 steps");
      }
      for (var raw : input) {
        index++;
        var step = raw.getAsJsonObject();
        var action = Action.parse(string(step.get("action")));
        var values = new LinkedHashMap<String, String>();
        if (action == Action.PREFERENCES) {
          if (step.size() == 1
              || !List.of("action", "scheme", "motion", "forcedColors")
                  .containsAll(step.keySet())) {
            throw new IllegalArgumentException("Unknown preference");
          }
          current = current.apply(step);
        } else {
          if (step.size() != 1 + action.fields.size()) {
            throw new IllegalArgumentException("Wrong arguments");
          }
          for (var name : action.fields) {
            var value =
                name.equals("status")
                    ? Integer.toString(
                        number(step, "status", 0, action == Action.FAIL_ONCE ? 400 : 100, 599))
                    : string(step.get(name));
            if (!step.has(name) || value.isBlank() && !name.equals("value")) {
              throw new IllegalArgumentException("Missing argument");
            }
            if (name.equals("path")) {
              validatePath(value);
            }
            if (name.equals("state") && !STATES.contains(value)) {
              throw new IllegalArgumentException("Unknown state");
            }
            if (name.equals("role") && !AccessibilityReport.ROLES.contains(value)) {
              throw new IllegalArgumentException("Unknown role");
            }
            values.put(name, value);
          }
        }
        steps.add(new Step(action, Map.copyOf(values), current));
      }
      return new JourneyPlan(width, height, density, initial, timeout, List.copyOf(steps));
    } catch (RuntimeException invalid) {
      throw new IllegalArgumentException(
          "Invalid journey "
              + (index == 0 ? "environment or steps" : "step " + index)
              + ". Check tessera api journey.",
          invalid);
    }
  }

  private static void validatePath(String path) {
    var uri = URI.create(path);
    if (!path.startsWith("/")
        || path.startsWith("//")
        || !path.equals(uri.getRawPath())
        || !uri.normalize().equals(uri)) {
      throw new IllegalArgumentException("Expected a local resource path");
    }
  }
}
