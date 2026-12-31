package dev.nthings.tessera.cli.browser;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.microsoft.playwright.CDPSession;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/// The pointer that a journey presses in one step and moves or releases in later ones. Playwright
/// holds down only a mouse, so a touch goes through the DevTools protocol of Chromium. The page
/// receives both as trusted events of one pointer, which it can capture.
final class JourneyPointer {
  /// The events of one move, so that a page sees the pointer travel.
  private static final int MOVES = 5;

  private record Point(double x, double y) {}

  private final Page page;
  private final int timeoutMs;
  private @Nullable CDPSession touch;
  private Point position = new Point(0, 0);

  JourneyPointer(Page page, int timeoutMs) {
    this.page = page;
    this.timeoutMs = timeoutMs;
  }

  /// Scrolls to `target` and presses the middle of its visible part.
  void down(Locator target, boolean touches) {
    // A trial waits until the target is stable and nothing covers it.
    target.hover(new Locator.HoverOptions().setTrial(true));
    position = middle(target);
    if (touches) {
      touch = page.context().newCDPSession(page);
      dispatch(touch, "touchStart", List.of(position));
    } else {
      page.mouse().move(position.x(), position.y());
      page.mouse().down();
    }
  }

  /// Moves in a straight line to the middle of the visible part of `target`, without scrolling.
  void move(Locator target) {
    var start = position;
    var end = middle(target);
    for (int i = 1; i <= MOVES; i++) {
      var part = (double) i / MOVES;
      position =
          new Point(
              start.x() + (end.x() - start.x()) * part, start.y() + (end.y() - start.y()) * part);
      if (touch == null) {
        page.mouse().move(position.x(), position.y());
      } else {
        dispatch(touch, "touchMove", List.of(position));
      }
    }
  }

  void up() {
    if (touch == null) {
      page.mouse().up();
    } else {
      end(touch, "touchEnd");
    }
  }

  /// Ends a touch as the system does when it takes the gesture over. A mouse has no such end.
  void cancel() {
    if (touch != null) {
      end(touch, "touchCancel");
    }
  }

  private void end(CDPSession session, String type) {
    dispatch(session, type, List.of());
    session.detach();
    touch = null;
  }

  private static void dispatch(CDPSession session, String type, List<Point> points) {
    var contacts = new JsonArray();
    for (var point : points) {
      var contact = new JsonObject();
      contact.addProperty("x", point.x());
      contact.addProperty("y", point.y());
      contacts.add(contact);
    }
    var event = new JsonObject();
    event.addProperty("type", type);
    event.add("touchPoints", contacts);
    session.send("Input.dispatchTouchEvent", event);
  }

  private Point middle(Locator target) {
    if (LayoutReport.viewport(target, timeoutMs).get("intersection") instanceof Map<?, ?> seen
        && number(seen, "width") > 0
        && number(seen, "height") > 0) {
      return new Point(
          number(seen, "x") + number(seen, "width") / 2,
          number(seen, "y") + number(seen, "height") / 2);
    }
    throw new IllegalStateException("The target is outside the viewport");
  }

  private static double number(Map<?, ?> box, String name) {
    return box.get(name) instanceof Number value ? value.doubleValue() : 0;
  }
}
