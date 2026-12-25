package dev.nthings.site.lab.adf;

import static org.assertj.core.api.Assertions.assertThat;

import dev.nthings.adf4j.AdfJson;
import java.util.Objects;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("JSON text")
class JsonTextTest {
  private static final String SAMPLE = AdfJson.write(Samples.INCIDENT);

  @Test
  @DisplayName("formatting changes only the spaces between tokens")
  void keepsTheDocument() {
    var formatted = JsonText.format(SAMPLE).text();

    assertThat(formatted).contains("\n");
    assertThat(AdfJson.parse(formatted).document()).isEqualTo(Samples.INCIDENT);
  }

  @Test
  @DisplayName("a value that fits stays on its line, and a longer one opens")
  void breaksOnlyLongValues() {
    assertThat(JsonText.format("{\"type\":\"rule\",\"attrs\":{\"level\":1}}").text())
        .isEqualTo("{\"type\": \"rule\", \"attrs\": {\"level\": 1}}");
    assertThat(JsonText.format("{\"a\":\"" + "x".repeat(70) + "\",\"b\":[1,2]}").text())
        .isEqualTo("{\n  \"a\": \"" + "x".repeat(70) + "\",\n  \"b\": [1, 2]\n}");
  }

  @Test
  @DisplayName("a pointer finds the text of its node")
  void findsNodes() {
    var text = JsonText.of(JsonText.format(SAMPLE).text());
    var range = Objects.requireNonNull(text.range("/content/2"));

    assertThat(text.text().substring(range.start(), range.end()))
        .startsWith("{")
        .contains("\"panelType\": \"warning\"")
        .endsWith("}");
    assertThat(text.range("/content/99")).isNull();
  }

  @Test
  @DisplayName("a string is read without its escapes")
  void readsStrings() {
    var text =
        JsonText.of(
            "{\"page\": {\"title\": \"\\\"A\\\" \\\\n \\u00e9\\ud83d\\ude00\\n/\\/\"}, \"size\": 1}");

    assertThat(text.string("/page/title")).isEqualTo("\"A\" \\n \u00e9\ud83d\ude00\n//");
    assertThat(text.string("/size")).isNull();
    assertThat(text.string("/none")).isNull();
    assertThat(JsonText.of("<html>").string("/error")).isNull();
  }
}
