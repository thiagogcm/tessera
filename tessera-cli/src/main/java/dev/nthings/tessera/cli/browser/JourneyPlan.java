package dev.nthings.tessera.cli.browser;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.nthings.tessera.cli.protocol.JourneyLanguage;
import dev.nthings.tessera.cli.protocol.JourneyLanguage.Action;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/// A small ordered language. Reject unrecognized keys before starting a browser, even on later
/// steps.
public record JourneyPlan(
    Viewport viewport, double density, Preferences preferences, int timeoutMs, List<Step> steps) {
  private static final List<String> SETTINGS =
      List.of("width", "height", "density", "timeoutMs", "steps");

  /// The actions that would press a second pointer or lose the page under the first.
  private static final Set<Action> NEEDS_FREE_POINTER =
      EnumSet.of(Action.ACTIVATE, Action.DRAG, Action.POINTER_DOWN, Action.RELOAD);

  /// The size of the viewport in CSS pixels.
  record Viewport(int width, int height) {
    static Viewport read(JsonObject data, double density) {
      var width = number(data, "width", 1440, 1, 8192);
      var height = number(data, "height", 900, 1, 8192);
      if (width * height * density * density > 64000000) {
        throw new Invalid("Too many pixels");
      }
      return new Viewport(width, height);
    }
  }

  /// One action with the viewport and the preferences that apply once it is done.
  record Step(
      Action action,
      Map<String, String> arguments,
      Viewport viewport,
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
    if (!JourneyLanguage.PREFERENCES.get(field).contains(value)) {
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
    if (names.isEmpty() || names.size() > JourneyLanguage.PROPERTIES.size()) {
      throw new Invalid("Choose checkpoint properties");
    }
    var result = new ArrayList<String>();
    for (var item : names) {
      var name = string(item);
      if (!JourneyLanguage.PROPERTIES.contains(name) || result.contains(name)) {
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
          .allMatch(
              key -> SETTINGS.contains(key) || JourneyLanguage.PREFERENCES.containsKey(key))) {
        throw new Invalid("Unknown plan field");
      }
      var timeout = number(object, "timeoutMs", 10000, 1, 30000);
      if (object.has("density") && !object.getAsJsonPrimitive("density").isNumber()) {
        throw new Invalid("Expected numeric density");
      }
      var density = object.has("density") ? object.getAsJsonPrimitive("density").getAsDouble() : 1;
      if (!(density >= 0.5 && density <= 4)) {
        throw new Invalid("Invalid pixel density");
      }
      var viewport = Viewport.read(object, density);
      var start = viewport;
      var pressed = "";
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
        var action =
            Action.named(string(step.get("action")))
                .orElseThrow(() -> new Invalid("Unknown action"));
        var values = new LinkedHashMap<String, String>();
        List<String> properties = List.of();
        if (action == Action.PREFERENCES) {
          if (step.size() == 1
              || !step.keySet().stream()
                  .allMatch(key ->
                      key.equals("action") || JourneyLanguage.PREFERENCES.containsKey(key))) {
            throw new Invalid("Unknown preference");
          }
          current = current.apply(step);
        } else {
          if (step.size() != 1 + action.fields().size()) {
            throw new Invalid("Wrong arguments");
          }
          if (!pressed.isEmpty() && NEEDS_FREE_POINTER.contains(action)) {
            throw new Invalid("Release or cancel the pointer first");
          }
          for (var field : action.fields()) {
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
            if (action == Action.VIEWPORT) {
              viewport = Viewport.read(step, density);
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
            if (name.equals("state") && !JourneyLanguage.STATES.contains(value)) {
              throw new Invalid("Unknown state");
            }
            if (name.equals("role") && !JourneyLanguage.ROLES.contains(value)) {
              throw new Invalid("Unknown role");
            }
            if (name.equals("pointer") && !JourneyLanguage.POINTERS.contains(value)) {
              throw new Invalid("Unknown pointer");
            }
            values.put(name, value);
          }
        }
        pressed = pressed(action, values.getOrDefault("pointer", pressed));
        var parsed = new Step(action, Map.copyOf(values), viewport, current, properties);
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
          parsed = new Step(action, saved.arguments(), viewport, current, saved.properties());
        }
        steps.add(parsed);
      }
      return new JourneyPlan(start, density, initial, timeout, List.copyOf(steps));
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

  /// The pointer still down after `action`, or none. `pointer` was down before it, or goes down
  /// with it.
  private static String pressed(Action action, String pointer) {
    return switch (action) {
      case POINTER_MOVE, POINTER_UP, POINTER_CANCEL -> {
        if (pointer.isEmpty()) {
          throw new Invalid("Press a pointer first");
        }
        if (action == Action.POINTER_CANCEL && !pointer.equals("touch")) {
          throw new Invalid("Only a touch can be cancelled");
        }
        yield action == Action.POINTER_MOVE ? pointer : "";
      }
      default -> pointer;
    };
  }

  /// Whether a step presses a touch, which needs Chromium.
  boolean touches() {
    return steps.stream().anyMatch(step -> step.get("pointer").equals("touch"));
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
