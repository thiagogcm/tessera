package dev.nthings.tessera.browser;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.nthings.tessera.css.CssColor;
import dev.nthings.tessera.css.Theme;
import dev.nthings.tessera.css.Tokens;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Browser root")
class BrowserRootTest {

  @Test
  @DisplayName("mounting with a theme that fails WCAG AA text contrast reports its diagnostics")
  void rejectsInaccessibleTheme() {
    var failing = Theme.defaults().with(Tokens.ACCENT_PRIMARY, CssColor.oklch(55, 0.18, 150));

    assertThatThrownBy(() -> BrowserRoot.mount("app", _ -> Live.fragment(), failing))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageStartingWith("Theme fails WCAG AA text contrast:\n[theme-contrast] ")
        .hasMessageContaining("--accent-primary");
  }
}
