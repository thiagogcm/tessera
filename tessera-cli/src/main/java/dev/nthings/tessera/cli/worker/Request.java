package dev.nthings.tessera.cli.worker;

import java.util.List;

/// One question for the worker process. The JSON form of the record is the wire format.
public sealed interface Request {
  default boolean replay() {
    return this instanceof Replay || this instanceof Journey;
  }

  record Journey(
      String route, String id, String engine, String plan, boolean run, String screenshots)
      implements Request {}

  default boolean preview() {
    return this instanceof Snapshot
        || this instanceof Prepare prepare && prepare.sources()
        || this instanceof Measure
        || this instanceof Publish publish && publish.sources();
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

  record Publish(String output, boolean sources, boolean sizes) implements Request {}

  record Snapshot(String destination) implements Request {}

  record Prepare(boolean sources) implements Request {}

  record Replay(String id, Measure measure) implements Request {}
}
