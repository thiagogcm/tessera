package dev.nthings.tessera.components;

import static dev.nthings.tessera.support.HtmlAssertions.assertThat;
import static dev.nthings.tessera.support.RenderedPage.renderMain;

import dev.nthings.tessera.support.AccessibleText;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("CopyButton")
class CopyButtonTest {

  @Test
  @DisplayName("renders a button with payload and live status and loads one copy script per page")
  void rendersCopyButtonsWithSingleScript() {
    var page =
        renderMain(
            CopyButton.of("curl https://example.com").label("Copy command"),
            CopyButton.of("token-123").copiedLabel("Done").failedLabel("Oops").hiddenStatus());

    var buttons = page.elements("button[data-tessera-copy]");
    assertThat(buttons).hasSize(2);
    assertThat(AccessibleText.name(buttons.getFirst())).isEqualTo("Copy command");
    assertThat(buttons.getFirst()).hasAttribute("data-tessera-copy", "curl https://example.com");
    assertThat(buttons.getLast())
        .hasAttribute("data-copied-label", "Done")
        .hasAttribute("data-failed-label", "Oops");
    assertThat(page.elements("[data-tessera-copy-status][aria-live=polite]")).hasSize(2);
    assertThat(page.elements("script[type=module]")).hasSize(1);
  }
}
