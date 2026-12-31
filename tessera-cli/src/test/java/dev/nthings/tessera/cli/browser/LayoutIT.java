package dev.nthings.tessera.cli.browser;

import static dev.nthings.tessera.cli.browser.Inspections.*;
import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.px;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.InstanceOfAssertFactories.LIST;

import dev.nthings.tessera.cli.protocol.Request.Inspection;
import dev.nthings.tessera.cli.protocol.Request.Measure;
import dev.nthings.tessera.css.Overflow;
import dev.nthings.tessera.css.WritingMode;
import dev.nthings.tessera.document.DocumentComponent;
import dev.nthings.tessera.document.PageScript;
import dev.nthings.tessera.page.PageDocument;
import java.util.List;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class LayoutIT {
  @ParameterizedTest
  @ValueSource(strings = {"chromium", "firefox"})
  void positionalProbesStayAtTheirOwnWidthWhenCardsReorder(String engine) {
    var request =
        new Measure(
            "/",
            "section",
            Inspection.LAYOUT,
            "",
            List.of(390, 1440),
            engine,
            "rest",
            "main[data-ready]",
            "",
            List.of());
    var reply =
        inspect(
            request,
            () -> {
              DocumentComponent report =
                  context -> {
                    context.contributeScript(
                        PageScript.of(
                            "cards",
                            """
                            const row = document.querySelector("main");
                            if (matchMedia("(min-width: 900px)").matches) row.append(row.firstElementChild);
                            row.dataset.ready = "true";
                            """));
                    return main(
                        section().text("Orders").inlineSize(px(210)),
                        section().text("Revenue").inlineSize(px(280)),
                        section().text("Forecast").ariaLabel("Forecast"));
                  };
              return PageDocument.of("Dashboard", report);
            });
    assertThat(reply.exit()).as(reply.text()).isZero();
    assertThat(reply.next())
        .anySatisfy(command ->
            assertThat(command)
                .containsSequence("--width", "390", "--width", "1440")
                .anyMatch(arg -> arg.contains("Forecast")));
    var byPosition =
        reply.next().stream()
            .filter(command -> command.stream().noneMatch(arg -> arg.contains("Forecast")))
            .toList();
    assertThat(byPosition)
        .isNotEmpty()
        .allSatisfy(command -> {
          assertThat(command).containsSequence("--ready", "main[data-ready]");
          assertThat(command).containsOnlyOnce("--width");
        });
    assertThat(byPosition)
        .anyMatch(command -> command.contains("390"))
        .anyMatch(command -> command.contains("1440"));
  }

  @ParameterizedTest
  @ValueSource(strings = {"chromium", "firefox"})
  void wideTimelineScrollsInsideItsPanelOnPhones(String engine) {
    var reply =
        inspect(
            measure(engine, Inspection.LAYOUT, "section", 390, 1024),
            () -> {
              var timeline =
                  section(div("Recorded minute").inlineSize(px(720)))
                      .ariaLabel("Timeline")
                      .overflowX(Overflow.AUTO);
              return PageDocument.of("Traffic", main(timeline));
            });
    var views = viewports(reply);
    var phone = views.get(0).getAsJsonObject("report");
    var panel = objects(phone, "boxes").getFirst();
    assertThat(phone.get("pageOverflowX").getAsInt()).isZero();
    assertThat(panel.get("overflowX").getAsInt()).isPositive();
    assertThat(panel.get("width").getAsDouble()).isBetween(300d, 390d);
    assertThat(
            panel
                .getAsJsonObject("origin")
                .getAsJsonObject("application")
                .get("file")
                .getAsString())
        .isEqualTo("LayoutIT.java");
    var desktop = views.get(1).getAsJsonObject("report");
    assertThat(objects(desktop, "boxes").getFirst().get("overflowX").getAsInt()).isZero();
  }

  @ParameterizedTest
  @CsvSource({
    "chromium,h1,width,inline-size",
    "chromium,h1,height,block-size",
    "chromium,p,width,block-size",
    "firefox,p,height,inline-size"
  })
  void followsAPhysicalSizeWithItsLogicalSize(
      String engine, String selector, String property, String logical) {
    var reply =
        inspect(
            property(engine, selector, property),
            () ->
                PageDocument.of(
                    "Service",
                    main(h1("Latency"), p("Traffic").writingMode(WritingMode.VERTICAL_RL))));
    assertThat(reply.next())
        .singleElement()
        .asInstanceOf(LIST)
        .containsSequence("--property", logical);
  }

  @ParameterizedTest
  @ValueSource(strings = {"chromium", "firefox"})
  void detectsAMisalignedLeftEdgeWithoutTreatingCollapsedContentAsABlockAtZero(String engine) {
    var report =
        report(
            inspect(
                measure(engine, Inspection.LAYOUT, "section", 390),
                () ->
                    PageDocument.of(
                        "Service",
                        main(
                            section().text("Latency"),
                            section().text("Traffic").ms(px(12.5)),
                            section().text("Legend").hidden()))));
    var edges = report.getAsJsonObject("edgeSpread");
    assertThat(edges.get("left").getAsDouble()).isEqualTo(12.5);
    assertThat(edges.get("right").getAsDouble()).isZero();
    assertThat(objects(report, "boxes").get(2).get("hasBox").getAsBoolean()).isFalse();
  }
}
