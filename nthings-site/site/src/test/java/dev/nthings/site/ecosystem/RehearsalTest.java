package dev.nthings.site.ecosystem;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

@DisplayName("The ecosystem of the post about verification")
class RehearsalTest {
  private static List<Integer> broken(Rehearsal run) {
    return run.claims().stream()
        .filter(claim -> !claim.holds())
        .map(claim -> run.claims().indexOf(claim) + 1)
        .toList();
  }

  @ParameterizedTest
  @EnumSource(Defect.class)
  @DisplayName("the server passes its own checks with every defect")
  void looksRightAlone(Defect defect) {
    assertThat(Rehearsal.of(defect).checks()).hasSize(6).allMatch(Rehearsal.Check::holds);
  }

  @ParameterizedTest
  @CsvSource({"WIDER_GRANT, 1", "LOOSE_TOKEN, 2", "LATE_WITHDRAWAL, 3", "OLD_DIRECTORY, 4"})
  @DisplayName("the complete flow finds each defect where it is")
  void findsDefects(Defect defect, int claim) {
    assertThat(broken(Rehearsal.of(defect))).containsExactly(claim);
  }

  @Test
  @DisplayName("every claim holds for a server without a defect")
  void acceptsTheServer() {
    assertThat(broken(Rehearsal.of(Defect.NONE))).isEmpty();
  }

  @Test
  @DisplayName("a claim names the call that shows whether it holds")
  void recordsEvidence() {
    var right = Rehearsal.of(Defect.NONE);
    var wrong = Rehearsal.of(Defect.WIDER_GRANT);

    assertThat(evidence(right, 0)).isEqualTo("Gives checking");
    assertThat(evidence(wrong, 0)).isEqualTo("Gives checking and savings");
    assertThat(evidence(right, 1)).isEqualTo("Refused: invalid_token");
    assertThat(evidence(right, 2)).isEqualTo("Refused: invalid_token");
    assertThat(evidence(right, 3)).isEqualTo("Refused: invalid_client");
    assertThat(evidence(Rehearsal.of(Defect.OLD_DIRECTORY), 3)).isEqualTo("Request accepted");
  }

  private static String evidence(Rehearsal run, int claim) {
    return run.events().get(run.claims().get(claim).evidence() - 1).answer();
  }

  @Test
  @DisplayName("the challenge of a verifier is the one in RFC 7636")
  void computesChallenges() {
    assertThat(Server.challenge("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"))
        .isEqualTo("E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM");
  }
}
