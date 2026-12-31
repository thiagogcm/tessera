package dev.nthings.tessera.visualization;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class LinkedSelectionTest {
  @Test
  void pointerAndKeyboardDoNotOverwriteTheInspector() {
    var selection = new LinkedSelection<>("build");
    selection.hover("lint");
    selection.focus("tests");
    assertThat(selection.highlighted()).isEqualTo("tests");
    selection.hover("deploy");
    selection.leave("lint");
    assertThat(selection.highlighted()).isEqualTo("deploy");
    assertThat(selection.selected()).isEqualTo("build");
    selection.leave("deploy");
    assertThat(selection.highlighted()).isEqualTo("tests");
    selection.select("lint");
    selection.blur("tests");
    assertThat(selection.highlighted()).isEqualTo("lint");
    selection.focus("tests");
    selection.clearPreview();
    assertThat(selection.highlighted()).isEqualTo("lint");
  }
}
