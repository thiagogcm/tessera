package dev.nthings.tessera.browser;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.microsoft.playwright.options.AriaRole;
import java.util.List;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.DisplayName;

/// Live content placed inside portable components, on the composition page.
@DisplayName("Composition")
class ComposeIT {

  @BothEngines
  @DisplayName("a button in a tab in a card opens a dialog whose field and button update the card")
  void placedContentKeepsItsHandlers(Session session) {
    session.open("/compose/");
    session.button("Cancel order").click();
    var dialog = session.role(AriaRole.DIALOG, "Cancel this order?");
    assertThat(dialog).isVisible();
    session.field("Reason").fill("late");
    session.button("Confirm").click();
    assertThat(dialog).isHidden();
    assertThat(session.text("Status: cancelled, late")).isVisible();
  }

  @BothEngines
  @DisplayName("a placed field that moves keeps its focus, text and caret, and its tab stays open")
  void placedFieldsKeepTheirState(Session session) {
    session.open("/compose/");
    session.role(AriaRole.TAB, "Details").click();
    var note = session.field("Note");
    note.fill("abc");
    Session.select(note, 1, 2, "forward");
    note.press("Control+Enter");

    assertThat(session.page().getByRole(AriaRole.TEXTBOX).first())
        .hasAttribute("aria-label", "Reference");
    assertThat(note).isFocused();
    assertThat(note).hasValue("abc");
    Assertions.assertThat(Session.caret(note)).isEqualTo(List.of(1, 2));
    assertThat(session.text("Note: abc")).isVisible();
    assertThat(session.role(AriaRole.TAB, "Details")).hasAttribute("aria-selected", "true");
  }
}
