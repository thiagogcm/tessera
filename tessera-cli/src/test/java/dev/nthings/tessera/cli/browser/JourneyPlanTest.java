package dev.nthings.tessera.cli.browser;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import com.microsoft.playwright.options.AriaRole;
import dev.nthings.tessera.cli.browser.JourneyPlan.Preferences;
import dev.nthings.tessera.cli.browser.JourneyPlan.Step;
import dev.nthings.tessera.cli.protocol.JourneyLanguage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Locale;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

@DisplayName("Journey plan")
class JourneyPlanTest {
  @TempDir Path directory;

  private JourneyPlan read(String json) throws IOException {
    return JourneyPlan.read(Files.writeString(directory.resolve("plan.json"), json));
  }

  @Test
  @DisplayName("preferences last until the next change, and a comparison reuses its checkpoint")
  void readsAPlan() throws IOException {
    var plan =
        read(
            """
            {"width":390,"scheme":"dark","steps":[
              {"action":"checkpoint","name":"query","selector":"input","properties":["value","focused"]},
              {"action":"preferences","motion":"no-preference"},
              {"action":"fill","selector":"input","value":""},
              {"action":"failOnce","path":"/a%20b.wasm","status":503},
              {"action":"compare","name":"query"}
            ]}
            """);

    assertThat(plan.width()).isEqualTo(390);
    assertThat(plan.density()).isEqualTo(1);
    assertThat(plan.preferences()).isEqualTo(new Preferences("dark", "reduce", "none"));
    var changed = new Preferences("dark", "no-preference", "none");
    assertThat(plan.steps())
        .extracting(Step::preferences)
        .containsExactly(plan.preferences(), changed, changed, changed, changed);
    assertThat(plan.steps().get(3).status()).isEqualTo(503);
    assertThat(plan.steps().getLast().get("selector")).isEqualTo("input");
    assertThat(plan.steps().getLast().properties()).containsExactly("value", "focused");
  }

  @Test
  @DisplayName("a plan can wait for each role that Playwright knows")
  void knowsEveryRole() {
    assertThat(JourneyLanguage.ROLES)
        .containsExactlyInAnyOrderElementsOf(
            Arrays.stream(AriaRole.values())
                .map(role -> role.name().toLowerCase(Locale.ROOT))
                .toList());
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "\"width\":0",
        "\"width\":390.5",
        "\"width\":\"390\"",
        "\"height\":8193",
        "\"density\":5",
        "\"width\":8000,\"height\":8000,\"density\":2",
        "\"timeoutMs\":60000",
        "\"scheme\":\"sepia\"",
        "\"engine\":\"firefox\""
      })
  @DisplayName("an unknown or unusable environment is refused")
  void rejectsAnEnvironment(String fields) {
    assertThatIllegalArgumentException()
        .isThrownBy(() -> read("{" + fields + ",\"steps\":[{\"action\":\"reload\"}]}"))
        .withMessageContaining("environment");
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "[]", "{}", "{\"steps\":[]}", "{\"steps\":{}}"})
  @DisplayName("a file without steps is refused")
  void rejectsAFileWithoutSteps(String json) {
    assertThatIllegalArgumentException().isThrownBy(() -> read(json));
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "{\"action\":\"failOnce\",\"resource\":\"search.image\",\"path\":\"/private\",\"status\":503}",
        "{\"action\":\"waitRequest\",\"status\":200}",
        "{\"action\":\"compare\",\"name\":\"unknown\"}",
        "{\"action\":\"compare\",\"name\":\"known\",\"selector\":\"#other\"}",
        "{\"action\":\"checkpoint\",\"name\":\"known\",\"selector\":\"input\",\"properties\":[\"value\"]}",
        "{\"action\":\"checkpoint\",\"name\":\"new\",\"selector\":\"input\",\"properties\":[]}",
        "{\"action\":\"checkpoint\",\"name\":\"new\",\"selector\":\"input\",\"properties\":[\"selection\",\"selection\"]}",
        "{\"action\":\"checkpoint\",\"name\":\"new\",\"selector\":\"input\",\"properties\":[\"innerText\"]}",
        "{\"action\":\"checkpoint\",\"name\":\"new\",\"selector\":\"input\",\"properties\":\"value\"}",
        "{\"action\":\"press\",\"key\":\" \"}",
        "{\"action\":\"press\",\"key\":\"Tab\",\"selector\":\"input\"}",
        "{\"action\":\"waitState\",\"selector\":\"input\",\"state\":\"visible\",\"value\":\"true\"}",
        "{\"action\":\"waitAccessible\",\"selector\":\"input\",\"role\":\"textarea\",\"name\":\"Private\"}",
        "{\"action\":\"preferences\"}",
        "{\"action\":\"preferences\",\"scheme\":\"sepia\"}",
        "{\"action\":\"failOnce\",\"path\":\"/a/../b\",\"status\":503}",
        "{\"action\":\"failOnce\",\"path\":\"/a\",\"status\":200}",
        "{\"action\":\"fill\",\"selector\":\"input\",\"value\":7}",
        "{\"action\":\"hover\",\"selector\":\"input\"}"
      })
  @DisplayName("a mistake in any step is found before the first runs, without quoting its values")
  void rejectsAStep(String step) {
    var plan =
        """
        {"steps":[
          {"action":"fill","selector":"input","value":"Private query"},
          {"action":"checkpoint","name":"known","selector":"input","properties":["value"]},
          %s
        ]}
        """
            .formatted(step);

    assertThatIllegalArgumentException()
        .isThrownBy(() -> read(plan))
        .withMessageContaining("step 3")
        .withMessageNotContaining("Private");
  }

  @ParameterizedTest
  @CsvSource(
      delimiter = '|',
      textBlock =
          """
          {"action":"wait"}                                                       | Unknown action
          {"action":"waitRequest","path":"/a","status":999}                       | Value out of range
          {"action":"waitState","selector":"a","state":"Private","value":"true"}  | Unknown state
          {"action":"fill","selector":"input","text":"Private"}                   | Missing value
          {"action":"preferences","scheme":"Private"}                             | Invalid scheme
          """)
  @DisplayName("the message names the broken rule and not the values of the plan")
  void namesTheBrokenRule(String step, String reason) {
    assertThatIllegalArgumentException()
        .isThrownBy(() -> read("{\"steps\":[%s]}".formatted(step)))
        .withMessage("Invalid journey step 1. " + reason + ". Check tessera api journey.");
  }
}
