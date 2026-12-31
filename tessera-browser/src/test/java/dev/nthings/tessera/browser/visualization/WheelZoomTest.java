package dev.nthings.tessera.browser.visualization;

import static org.assertj.core.api.Assertions.assertThat;

import dev.nthings.tessera.visualization.TimeViewport;
import dev.nthings.tessera.visualization.TimeWindow;
import org.junit.jupiter.api.Test;

class WheelZoomTest {
  private static final TimeWindow MINUTE = new TimeWindow(0, 60);
  private static final TimeViewport DETAIL = new TimeViewport(MINUTE, new TimeWindow(20, 34), 1);

  private static TimeViewport turn(WheelZoom zoom, TimeViewport view, double turn, int events) {
    for (int i = 0; i < events; i++) {
      view = zoom.turn(view, turn, 27);
    }
    return view;
  }

  @Test
  void smallTurnsAddUpToTheSameZoomAsOneLargeTurn() {
    assertThat(DETAIL.zoom(Math.pow(2, -.02), .5)).isEqualTo(DETAIL);
    var once = turn(new WheelZoom(), DETAIL, 1, 1);
    assertThat(once.window()).isEqualTo(new TimeWindow(13, 41));
    assertThat(turn(new WheelZoom(), DETAIL, 1 / 64.0, 64)).isEqualTo(once);
  }

  @Test
  void aWheelNotchWidensAndNarrowsShortRanges() {
    var three = new TimeViewport(MINUTE, new TimeWindow(26, 29), 1);
    assertThat(turn(new WheelZoom(), three, .2, 2).window().duration()).isEqualTo(4);
    assertThat(turn(new WheelZoom(), three, -.2, 2).window().duration()).isEqualTo(2);
  }

  @Test
  void otherNavigationAndAReversedWheelStartAgain() {
    var zoom = new WheelZoom();
    assertThat(turn(zoom, DETAIL, 1, 2000)).isEqualTo(DETAIL.reset());
    assertThat(zoom.turn(DETAIL.reset(), -1, 30).window()).isEqualTo(new TimeWindow(15, 45));
    turn(zoom, DETAIL, .04, 1);
    var other = DETAIL.panBuckets(5);
    assertThat(zoom.turn(other, .04, 32)).isEqualTo(other);
  }

  @Test
  void aMovedPointerZoomsFromWhatIsShown() {
    var zoom = new WheelZoom();
    var hour = new TimeViewport(new TimeWindow(0, 3600), new TimeWindow(0, 3600), 1);
    var near = zoom.turn(hour, -1, 1800);
    assertThat(near.window()).isEqualTo(new TimeWindow(900, 2700));
    assertThat(zoom.turn(near, -.01, 2700).window()).isEqualTo(new TimeWindow(912, 2700));
  }
}
