package dev.nthings.tessera.document;

import static dev.nthings.tessera.core.Elements.a;
import static dev.nthings.tessera.core.Elements.br;
import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.core.Elements.output;
import static dev.nthings.tessera.core.Elements.span;
import static dev.nthings.tessera.css.CssLength.px;
import static dev.nthings.tessera.support.HtmlAssertions.assertThat;
import static dev.nthings.tessera.support.HtmlAssertions.assertThatIllegalStateException;
import static dev.nthings.tessera.support.RenderedPage.renderMain;

import dev.nthings.tessera.components.Drawer;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.document.components.DocLayout;
import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class HostCaptureTest {
  @Test
  void orderedStreamsKeepEncounterOrderInEveryParent() {
    var labels = IntStream.range(0, 128).mapToObj(Integer::toString).toList();
    var tag = div().children(labels.parallelStream().map(Elements::span));
    var layout = DocLayout.of().children(labels.parallelStream().map(Elements::span));
    for (var parent : List.of(tag, layout)) {
      assertThat(renderMain(parent).elements("span").eachText()).containsSubsequence(labels);
    }
  }

  @Test
  void textAndChildFactoriesComposeWithExistingMethodReferences() {
    var labels = Stream.of("<Total>").map(Elements::div).toList();
    var body =
        div(span("Before"))
            .children(labels.getFirst(), Documents.late(_ -> output("A & B")))
            .child(span("After"));
    var page = renderMain(body);
    assertThat(page.html())
        .contains(
            "<span>Before</span><div>&lt;Total&gt;</div><output>A &amp;"
                + " B</output><span>After</span>");
  }

  @Test
  void supplyingChildrenAtConstructionStillRejectsVoidHosts() {
    assertThatIllegalStateException().isThrownBy(() -> br().child(span("Invalid")));
  }

  @Test
  void aCopyCapturesTheHostAndLeavesChildObjectsAndLateContentLive() {
    var child = span("Shared");
    var second = div(child).title("First").fontSize(px(13));
    var late = new StringBuilder();
    var first = second.copy().child(Documents.late(_ -> span(late.toString()))).child(span("Last"));
    second.title("Second").fontSize(px(27)).child(span("Added"));
    child.text(" edit");
    late.append("Late");

    var page = renderMain(first, second);
    var before = page.element("div[title=First]");
    var after = page.element("div[title=Second]");
    assertThat(before.select("span").eachText()).containsExactly("Shared edit", "Late", "Last");
    assertThat(after.select("span").eachText()).containsExactly("Shared edit", "Added");
    assertThat(page.ruleOf(before)).contains("font-size:13px");
    assertThat(page.ruleOf(after)).contains("font-size:27px");
  }

  @Test
  void conversionKeepsBoundReferencesButIsolatesLaterEditsInBothDirections() {
    var host = div().id(ElementRef.page("section"));
    var link = a(host.ref(), "Jump");
    var converted = host.toTagElement().title("Converted");
    host.title("Later");
    var page = renderMain(link, converted);
    assertThat(page.element("a")).hasAttribute("href", "#section");
    assertThat(page.element("#section")).hasAttribute("title", "Converted");
    assertThat(renderMain(host).element("#section")).hasAttribute("title", "Later");
  }

  @Test
  void aTriggerKeepsItsDeferredTargetAcrossIndependentCopies() {
    var drawer = Drawer.of("Navigation").body(span("Links"));
    var trigger = drawer.triggerButton("Open");
    var disabled = trigger.toTagElement().boolAttr("disabled");
    var page = renderMain(trigger, disabled, Documents.deferred(drawer));
    var buttons = page.elements("main button");
    assertThat(buttons).hasSize(2);
    assertThat(buttons.getFirst()).doesNotHaveAttribute("disabled");
    assertThat(buttons.getLast()).hasAttribute("disabled");
    for (var button : buttons) {
      assertThat(page.target(button, "commandfor")).isSameAs(page.element("dialog"));
    }
  }
}
