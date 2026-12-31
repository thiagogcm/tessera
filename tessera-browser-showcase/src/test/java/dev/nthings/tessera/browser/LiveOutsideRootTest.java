package dev.nthings.tessera.browser;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.components.Card;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.page.CompilationException;
import dev.nthings.tessera.page.PageDocument;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Live content in a static page")
class LiveOutsideRootTest {

  @Test
  @DisplayName("each handler and effect placed in a page is reported")
  void reportsLiveContentInAPage() {
    var save = LiveElement.of(Elements.button("Save")).onClick(() -> {});
    var page =
        PageDocument.of(
            "Draft",
            Card.of("Draft").scopeId("draft").body(save, Live.effect("autosave", _ -> {})));

    var failure =
        catchThrowableOfType(CompilationException.class, () -> Compiler.forPage().compile(page));

    assertThat(failure.diagnostics())
        .extracting(diagnostic -> diagnostic.rule())
        .containsExactly("live-outside-root", "live-outside-root");
  }
}
