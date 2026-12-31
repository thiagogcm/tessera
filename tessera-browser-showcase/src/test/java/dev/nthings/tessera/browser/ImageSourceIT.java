package dev.nthings.tessera.browser;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.assertions.PlaywrightAssertions;
import com.microsoft.playwright.options.AriaRole;
import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.document.Documents;
import dev.nthings.tessera.inspect.BrowserSource;
import dev.nthings.tessera.page.PageDocument;
import dev.nthings.tessera.site.SiteDefinition;
import dev.nthings.tessera.site.SiteRoute;
import dev.nthings.tessera.webimage.GraalWebImage;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

class ImageSourceIT {
  private static BrowserSource source(Locator locator) {
    return BrowserSource.from(locator.evaluate(BrowserSource.script()));
  }

  @BothEngines
  @EnabledIfSystemProperty(named = "tessera.sources", matches = "true")
  void chartDefinitionsSurviveUpdatesAndAReusedButtonChangesCaller(Session session) {
    session.open("/monitor/");
    var latency = session.role(AriaRole.SLIDER, "Response time");
    var traffic = session.role(AriaRole.SLIDER, "Requests per second");
    var duration = source(latency);
    var volume = source(traffic);
    assertThat(volume.application()).isNotNull().isNotEqualTo(duration.application());
    assertThat(volume.dimensions()).isNotNull().isNotEqualTo(duration.dimensions());
    assertThat(volume.renderer()).isNotNull().isEqualTo(duration.renderer());
    assertThat(volume.placementCaller()).isNotNull().isNotEqualTo(duration.placementCaller());
    traffic.press("ArrowLeft");
    // The key pauses the feed. Its render has committed once the button changes.
    PlaywrightAssertions.assertThat(session.button("Follow live")).isVisible();
    assertThat(source(traffic)).isEqualTo(volume);

    var action = session.button("Pin peak");
    var original = action.evaluateHandle("button => button");
    var pin = source(action);
    action.click();
    var clear = session.button("Clear pin");
    assertThat(clear.evaluate("(button, original) => button === original", original))
        .isEqualTo(true);
    var unpin = source(clear);
    assertThat(unpin.caller()).isNotNull().isNotEqualTo(pin.caller());
    assertThat(unpin.application()).isEqualTo(pin.application());
    original.dispose();
  }

  @BothEngines
  @EnabledIfSystemProperty(named = "tessera.sources", matches = "true")
  void movingAKeyedRowRetainsTheSiteOfItsField(Session session) {
    session.open("/lists/");
    var entry = session.field("Entry b");
    var initial = source(entry);
    assertThat(initial.application()).isNotNull();
    entry.press("Alt+ArrowUp");
    PlaywrightAssertions.assertThat(session.page().locator("input[name^=entry-]").first())
        .hasAccessibleName("Entry b");
    assertThat(source(entry)).isEqualTo(initial);
  }

  @BothEngines
  @EnabledIfSystemProperty(named = "tessera.sources", matches = "false")
  void releaseImagesLeaveNoJavaLocationsOnLiveControls(Session session) {
    session.open("/monitor/");
    var traffic = session.role(AriaRole.SLIDER, "Requests per second");
    assertThat(source(traffic).status()).isEqualTo("unknown");
  }

  @Test
  @EnabledIfSystemProperty(named = "tessera.sources", matches = "true")
  void cachedDevelopmentImagesAreSafeToLoadOnWorkersButCannotBeRepublished() {
    var path = Path.of(System.getProperty("wasm.build"));
    var bundle =
        CompletableFuture.supplyAsync(() -> GraalWebImage.read(path.resolve("tessera-demo.twi")))
            .join();
    var document =
        PageDocument.of(
            "Monitor", Documents.wasmMount("monitor", "monitor", bundle, Elements.p("Loading")));
    var release = Compiler.forPage();
    assertThat(release.withSources(true).compile(document).html()).contains("Loading");
    assertThatIllegalArgumentException()
        .isThrownBy(() -> release.compile(document))
        .withMessageContaining("source locations");
    var site = SiteDefinition.of(SiteRoute.of("/", document));
    assertThatIllegalArgumentException()
        .isThrownBy(() -> Compiler.forSite().compile(site))
        .withMessageContaining("source locations");
  }
}
