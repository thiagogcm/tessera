package dev.nthings.tessera.markdown;

import static dev.nthings.tessera.core.Elements.h1;
import static dev.nthings.tessera.core.Elements.h3;
import static dev.nthings.tessera.diagnostic.Diagnostic.Severity.ERROR;
import static dev.nthings.tessera.diagnostic.Diagnostic.Severity.WARNING;
import static dev.nthings.tessera.diagnostic.EditorialRule.HEADING_LEVEL_SKIP;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.compiler.Inspector;
import dev.nthings.tessera.core.Component;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.diagnostic.ContentOrigin;
import dev.nthings.tessera.diagnostic.Diagnostic;
import dev.nthings.tessera.document.Documents;
import dev.nthings.tessera.inspect.SourceTracking;
import dev.nthings.tessera.page.CompilationException;
import dev.nthings.tessera.page.PageDocument;
import dev.nthings.tessera.site.SiteDefinition;
import dev.nthings.tessera.site.SiteRoute;
import java.util.List;
import org.junit.jupiter.api.Test;

class ImportedContentTest {
  private static final ContentOrigin ARCHIVE = ContentOrigin.named("Handbook archive");
  private static final Markdown IMPORT = Markdown.of().withOrigin(ARCHIVE).withHeadingPermalinks();
  private static final Compiler SITE = Compiler.forSite().withWarning(ARCHIVE, HEADING_LEVEL_SKIP);

  private static PageDocument guide(String name, String body) {
    return PageDocument.of("Guide", IMPORT.parse(name, body).body());
  }

  @Test
  void theHostMustExplicitlyAllowThisImportOnThisCompiler() {
    for (var tracing : List.of(false, true)) {
      SourceTracking.run(
          tracing,
          () -> {
            var guide = guide("private/guide.md", "# Start\n\n### Install");
            var strict = Compiler.forPage().withSources(tracing);
            var failure =
                assertThatExceptionOfType(CompilationException.class)
                    .isThrownBy(() -> strict.compile(guide))
                    .actual();
            assertThat(failure.diagnostics().getFirst().severity()).isEqualTo(ERROR);

            var compiler = strict.withWarning(ARCHIVE, HEADING_LEVEL_SKIP);
            var page = compiler.compile(guide);
            assertThat(page.html())
                .contains("Install")
                .doesNotContain("private/guide.md", "Handbook archive");
            var warning = page.warnings().getFirst();
            assertThat(warning.severity()).isEqualTo(WARNING);
            assertThat(warning.format())
                .contains("heading-level-skip", "private/guide.md:3:1", "level 2");
            assertThat(Inspector.of(compiler).tree(guide).warnings()).containsExactly(warning);
            assertThat(Inspector.of(compiler).styles(() -> guide).forProperty("color").warnings())
                .containsExactly(warning);
            return page;
          });
    }
  }

  @Test
  void theSameNameCannotGrantAnExceptionToOtherContentOnThePage() {
    var current = Markdown.of().withOrigin(ContentOrigin.named("Handbook archive"));
    var page =
        PageDocument.of(
            "Migration",
            Documents.fragment(
                IMPORT.parse("guide.md", "# Old\n\n### Deploy").body(),
                current.parse("guide.md", "# Revised\n\n### Migrate").body(),
                h1("First party"),
                h3("Contacts")));
    var failure =
        assertThatExceptionOfType(CompilationException.class)
            .isThrownBy(() -> SITE.compile(page))
            .actual();
    assertThat(failure.diagnostics())
        .extracting(Diagnostic::severity)
        .containsExactly(WARNING, ERROR, ERROR);
    assertThat(failure.getMessage()).contains("2 errors and 1 warning", "migrate");
  }

  @Test
  void aDeferredImporterCannotGivePrebuiltChildrenItsPermission() {
    for (var tracing : List.of(false, true)) {
      SourceTracking.run(
          tracing,
          () -> {
            var existing = h3("Support");
            Component policy = _ -> h3("Returns");
            var existingComponent = policy.intoElement();
            Component panel =
                _ ->
                    Elements.div(
                        h1("Archive"), h3("Install"),
                        h1("Current"), existing,
                        h1("Orders"), existingComponent);
            var imported = Elements.at(ARCHIVE.at("history.txt", 6, 1), () -> panel);
            var guide = PageDocument.of("Guide", imported);
            var failure =
                assertThatExceptionOfType(CompilationException.class)
                    .isThrownBy(() -> SITE.withSources(tracing).compile(guide))
                    .actual();
            assertThat(failure.diagnostics())
                .extracting(Diagnostic::severity)
                .containsExactly(WARNING, ERROR, ERROR);
            assertThat(failure.diagnostics().getFirst().format()).contains("history.txt:6:1");
            return guide;
          });
    }
  }

  @Test
  void warningOnlyRoutesKeepTheirOrderWhenAnotherRouteFails() {
    var first = SiteRoute.of("/start", guide("start.md", "# Welcome\n\n### Quickstart"));
    var second = SiteRoute.of("/guide", guide("guide.md", "# Guide\n\n### Help"));
    var compiled = SITE.compile(SiteDefinition.of(first, second));
    assertThat(compiled.warnings())
        .extracting(w -> w.location().route())
        .containsExactly("/start", "/guide");
    assertThat(compiled.page("/guide/").warnings())
        .extracting(w -> w.location().source().file())
        .containsExactly("guide.md");

    var unsafe = SiteRoute.of("/old", guide("old.md", "[Obsolete](javascript:alert)"));
    var failure =
        assertThatExceptionOfType(CompilationException.class)
            .isThrownBy(() -> SITE.compile(SiteDefinition.of(first, unsafe, second)))
            .actual();
    assertThat(failure.diagnostics())
        .extracting(Diagnostic::severity)
        .containsExactly(WARNING, ERROR, WARNING);
    assertThat(failure.diagnostics().get(1).rule()).isEqualTo("script-url");
    assertThat(failure.getMessage()).contains("1 error and 2 warnings", "/old", "old.md:1:1");
  }

  @Test
  void aMissingAssetStillRejectsTheSiteAfterPageValidation() {
    var guide = guide("guide.md", "# Reader\n\n### PDF\n\n[Guide](/missing.pdf)");
    var failure =
        assertThatExceptionOfType(CompilationException.class)
            .isThrownBy(() -> SITE.compile(SiteDefinition.of(SiteRoute.of("/", guide))))
            .actual();
    assertThat(failure.diagnostics())
        .extracting(Diagnostic::rule)
        .containsExactly("heading-level-skip", "missing-route-or-asset");
    assertThat(failure.diagnostics().getLast().severity()).isEqualTo(ERROR);
  }
}
