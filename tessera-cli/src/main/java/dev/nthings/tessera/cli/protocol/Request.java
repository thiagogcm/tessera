package dev.nthings.tessera.cli.protocol;

import java.util.List;

/// One question for the worker process. The JSON form of the record is the wire format.
public sealed interface Request {
  /// Whether the answer comes from a saved publication, without the project.
  default boolean replay() {
    return this instanceof Replay || this instanceof Journey;
  }

  record Journey(
      String route, String id, String engine, String plan, boolean run, String screenshots)
      implements Request {}

  /// Whether the worker compiles with Java source locations.
  default boolean sources() {
    return this instanceof Preview || this instanceof Measure;
  }

  record ListRoutes() implements Request {}

  record Tree(String route) implements Request {}

  record Declarations(String route, String property, String key, String token, boolean overrides)
      implements Request {}

  enum Inspection {
    PROPERTY,
    LAYOUT,
    ACCESSIBILITY,
    KEYBOARD
  }

  record Measure(
      String route,
      String selector,
      Inspection mode,
      String property,
      List<Integer> widths,
      String engine,
      String state,
      String ready,
      String from,
      List<String> keys)
      implements Request {}

  /// An empty output requests a snapshot only.
  record Publish(String output, boolean sources, boolean sizes) implements Request {}

  /// Compiles the site into a temporary archive for the preview server.
  record Preview(String destination) implements Request {}

  record Replay(String id, Measure measure) implements Request {}
}
