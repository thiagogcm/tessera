package dev.nthings.tessera.browser;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;

final class ParticlePlotIT {
  @BothEngines
  @DisplayName("changing perspective and previewing a sample leave the orbital history intact")
  void inspectOrbits(Session session) {
    session.open("/orbits/");
    var initial = image(session);
    session.button("Change angle").click();
    assertThat(image(session)).isNotEqualTo(initial);
    session.button("Change angle").click();
    assertThat(image(session)).isEqualTo(initial);

    session.button("Advance a quarter turn").click();
    var quarter = image(session);
    assertThat(quarter).isNotEqualTo(initial);
    session.button("Preview next position").click();
    assertThat(image(session)).isNotEqualTo(quarter);
    session.button("Advance a quarter turn").click();
    var halfway = image(session);

    // Come back to the same point with the same path, this time without the preview.
    for (int i = 0; i < 4; i++) {
      session.button("Advance a quarter turn").click();
    }
    assertThat(image(session)).isEqualTo(halfway);
  }

  private static Object image(Session session) {
    return session.page().locator("canvas").evaluate("canvas => canvas.toDataURL()");
  }
}
