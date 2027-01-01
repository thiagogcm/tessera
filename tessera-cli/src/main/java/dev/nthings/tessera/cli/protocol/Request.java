package dev.nthings.tessera.cli.protocol;

import java.util.List;

/// One question for the worker process. The JSON form of the record is the wire format.
public sealed interface Request {
  /// Whether the answer needs the browser tools.
  default boolean browser() {
    return false;
  }

  /// Answered from a saved publication, without the project.
  sealed interface Saved extends Request {}

  /// Answered by loading the project's classes and compiling its site.
  sealed interface Live extends Request {
    /// Whether the build and the compilation include Java source locations.
    default boolean sources() {
      return false;
    }
  }

  record Journey(
      String route, String id, String engine, String plan, boolean run, String screenshots)
      implements Saved {
    @Override
    public boolean browser() {
      return run;
    }
  }

  record Replay(String id, Measure measure) implements Saved {
    @Override
    public boolean browser() {
      return true;
    }
  }

  record ReplayProfile(String id, Profile profile) implements Saved {
    @Override
    public boolean browser() {
      return true;
    }
  }

  record Profile(
      String route,
      String engine,
      int width,
      int height,
      String ready,
      int warmupMs,
      int durationMs,
      boolean uncapped)
      implements Live {
    @Override
    public boolean browser() {
      return true;
    }
  }

  record ListRoutes() implements Live {}

  record Tree(String route) implements Live {}

  record Declarations(String route, String property, String key, String token, boolean overrides)
      implements Live {}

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
      implements Live {
    @Override
    public boolean browser() {
      return true;
    }

    @Override
    public boolean sources() {
      return true;
    }
  }

  /// An empty output requests a snapshot only.
  record Publish(String output, boolean sources, boolean sizes) implements Live {}

  /// Compiles the site into a temporary archive for the preview server.
  record Preview(String destination) implements Live {
    @Override
    public boolean sources() {
      return true;
    }
  }
}
