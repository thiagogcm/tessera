package dev.nthings.tessera.visualization;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import org.junit.jupiter.api.Test;

class SeriesViewTest {
  @Test
  void navigatingFreezesTheEntireSnapshotUntilFollow() {
    var history = new RollingSeries<Integer>(60, Integer::sum);
    history.add(23, 10);
    history.add(59, 5);
    var view = new SeriesView<>(history.snapshot(59));
    view.navigate(view.viewport().brush(27, 20));
    assertThat(view.following()).isFalse();
    assertThat(view.visible().window()).isEqualTo(new TimeWindow(20, 27));
    assertThat(view.overview().samples()).hasSize(2);
    assertThat(view.visible().samples()).hasSize(1);
    var sample = view.visible().samples().getFirst();
    view.pin(sample);
    history.add(23, 40);
    view.update(history.snapshot(60));
    assertThat(view.visible().samples()).containsExactly(sample);
    history.add(140, 4);
    view.update(history.snapshot(140));
    assertThat(view.visible().samples()).containsExactly(sample);
    var stale = view.viewport();
    view.follow();
    assertThat(view.following()).isTrue();
    assertThat(view.visible().window()).isEqualTo(new TimeWindow(81, 140));
    assertThat(view.visible().samples().getFirst().value()).isEqualTo(4);
    assertThat(view.pinned()).contains(sample);
    assertThatIllegalArgumentException().isThrownBy(() -> view.navigate(stale));
    assertThat(view.following()).isTrue();
    view.unpin();
    assertThat(view.pinned()).isEmpty();
  }

  @Test
  void pausingWhileEmptyAndPinningAtTheLiveEdgeAreIndependent() {
    var history = new RollingSeries<String>(3, String::concat);
    var view = new SeriesView<>(history.snapshot(7));
    view.pause();
    history.add(8, "first");
    view.update(history.snapshot(8));
    assertThat(view.visible().samples()).isEmpty();
    view.follow();
    view.pin(view.visible().samples().getFirst());
    assertThat(view.following()).isFalse();
    history.add(8, "second");
    view.update(history.snapshot(8));
    view.follow();
    assertThat(view.visible().samples().getFirst().value()).isEqualTo("firstsecond");
    assertThat(view.pinned().orElseThrow().value()).isEqualTo("first");
  }

  @Test
  void aVisibleSliceChangesOnlyOnNavigationOrFollow() {
    var history = new RollingSeries<Integer>(60, Integer::sum);
    history.add(10, 1);
    history.add(25, 2);
    var view = new SeriesView<>(history.snapshot(59));
    TimeNavigation controls = view;
    controls.navigate(controls.viewport().centered(25, 14));
    var rendered = view.visible();
    assertThat(rendered.window()).isEqualTo(new TimeWindow(18, 32));
    assertThat(rendered.samples()).hasSize(1);
    history.add(25, 3);
    view.update(history.snapshot(59));
    controls.navigate(controls.viewport());
    assertThat(view.visible()).isSameAs(rendered);
    assertThat(view.visible().samples().getFirst().value()).isEqualTo(2);
    view.follow();
    assertThat(view.visible()).isSameAs(view.overview()).isSameAs(history.snapshot(59));
    assertThat(view.visible().latest().orElseThrow().value()).isEqualTo(5);
    assertThatNullPointerException().isThrownBy(() -> view.pin(null));
    assertThat(view.following()).isTrue();
  }
}
