package dev.nthings.tessera.cli;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.List;

/// Reads values from the JSON the command line prints. A path such as `data.steps.0.url` names
/// members and array positions.
final class JsonReply {
  private JsonReply() {}

  static JsonElement at(JsonElement json, String path) {
    var value = json;
    for (var name : path.split("\\.")) {
      var next =
          value.isJsonArray()
              ? value.getAsJsonArray().get(Integer.parseInt(name))
              : value.getAsJsonObject().get(name);
      if (next == null) {
        throw new AssertionError("No " + name + " of " + path + " in " + json);
      }
      value = next;
    }
    return value;
  }

  static JsonObject object(JsonElement json, String path) {
    return at(json, path).getAsJsonObject();
  }

  static JsonArray list(JsonElement json, String path) {
    return at(json, path).getAsJsonArray();
  }

  static List<String> strings(JsonArray json) {
    return json.asList().stream().map(JsonElement::getAsString).toList();
  }

  static String text(JsonElement json, String path) {
    return at(json, path).getAsString();
  }

  static boolean flag(JsonElement json, String path) {
    return at(json, path).getAsBoolean();
  }

  static int integer(JsonElement json, String path) {
    return at(json, path).getAsInt();
  }

  static double number(JsonElement json, String path) {
    return at(json, path).getAsDouble();
  }
}
