package dev.nthings.tessera.showcase;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class ShowcaseSiteTest {
  @Test
  void reportsTheSelectedTabOverrideInTheNavigationRecipe() {
    var report =
        ShowcaseSite.styles("/navigation/", List.of("--overrides", "--property", "font-weight"));
    assertThat(report)
        .containsSubsequence(
            "components  content-tabs-",
            "--demo-tabs]",
            "[aria-selected=\"true\"]",
            "font-weight: 700  at ShowcaseTabs.java:",
            "replaced font-weight: 600")
        .doesNotContain("padding-inline:", "FormsPage.java");
  }

  @Test
  void tokenLookupStartsAtTheConfiguredRoot() {
    var report = ShowcaseSite.styles("/forms/", List.of("--token", "--control-font-size"));
    assertThat(report)
        .containsSubsequence(
            "theme  :root", "--control-font-size: var(--font-size-sm)", "--font-size-sm: 0.875rem")
        .doesNotContain("--space-4:");
  }
}
