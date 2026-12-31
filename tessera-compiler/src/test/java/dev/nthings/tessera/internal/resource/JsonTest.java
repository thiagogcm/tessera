package dev.nthings.tessera.internal.resource;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("JSON text")
class JsonTest {
  @Test
  @DisplayName("a strict parser reads every string back")
  void roundTripsStrings() {
    var text =
        IntStream.rangeClosed(0, 0x100)
            .mapToObj(c -> "a" + (char) c)
            .collect(Collectors.joining("", "", "\\u0041 \u2028 😀"));

    assertThat(dev.nthings.tessera.support.Json.parse(Json.string(text)).string()).isEqualTo(text);
  }
}
