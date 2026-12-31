package dev.nthings.tessera.cli.browser;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class JourneyPlanTest {
  @ParameterizedTest
  @ValueSource(
      strings = {
        """
        {"action":"failOnce","resource":"search.image","path":"/private","status":503}
        """,
        """
        {"action":"waitRequest","status":200}
        """,
        """
        {"action":"compare","name":"unknown"}
        """,
        """
        {"action":"compare","name":"known","selector":"#other"}
        """,
        """
        {"action":"checkpoint","name":"known","selector":"input","properties":["value"]}
        """,
        """
        {"action":"checkpoint","name":"new","selector":"input","properties":[]}
        """,
        """
        {"action":"checkpoint","name":"new","selector":"input","properties":["selection","selection"]}
        """,
        """
        {"action":"checkpoint","name":"new","selector":"input","properties":["innerText"]}
        """,
        """
        {"action":"checkpoint","name":"new","selector":"input","properties":"value"}
        """
      })
  void validatesTheWholePlanBeforeActions(String step, @TempDir Path directory) throws IOException {
    var path =
        Files.writeString(
            directory.resolve("plan.json"),
            """
            {"steps":[
              {"action":"fill","selector":"input","value":"Private query"},
              {"action":"checkpoint","name":"known","selector":"input","properties":["value"]},
              %s
            ]}
            """
                .formatted(step));
    assertThatThrownBy(() -> JourneyPlan.read(path))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("step 3")
        .hasMessageNotContaining("Private");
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
  void namesTheBrokenRuleWithoutQuotingThePlan(String step, String reason, @TempDir Path directory)
      throws IOException {
    var path =
        Files.writeString(directory.resolve("plan.json"), "{\"steps\":[%s]}".formatted(step));
    assertThatThrownBy(() -> JourneyPlan.read(path))
        .hasMessage("Invalid journey step 1. " + reason + ". Check tessera api journey.");
  }
}
