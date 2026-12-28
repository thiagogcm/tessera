package dev.nthings.tessera.document;

import static dev.nthings.tessera.core.Elements.a;
import static dev.nthings.tessera.core.Elements.br;
import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.core.Elements.output;
import static dev.nthings.tessera.core.Elements.span;
import static dev.nthings.tessera.css.CssLength.px;
import static dev.nthings.tessera.support.HtmlAssertions.assertThat;
import static dev.nthings.tessera.support.HtmlAssertions.assertThatIllegalStateException;
import static dev.nthings.tessera.support.RenderedPage.renderDocumentMain;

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
    var portable = div().children(labels.parallelStream().map(Elements::span));
    var document = DocumentElement.of(div()).children(labels.parallelStream().map(Elements::span));
    var layout = DocLayout.of().children(labels.parallelStream().map(Elements::span));
    for (var parent : List.of(portable, document, layout)) {
      assertThat(renderDocumentMain(parent).elements("span").eachText())
          .containsSubsequence(labels);
    }
  }

  @Test
  void textAndChildFactoriesComposeWithExistingMethodReferences() {
    var labels = Stream.of("<Total>").map(Elements::div).map(DocumentElement::of).toList();
    var body =
        DocumentElement.of(
                div(span("Before")), labels.getFirst(), Documents.late(_ -> output("A & B")))
            .child(span("After"));
    var page = renderDocumentMain(body);
    assertThat(page.html())
        .contains(
            "<span>Before</span><div>&lt;Total&gt;</div><output>A &amp;"
                + " B</output><span>After</span>");
  }

  @Test
  void supplyingChildrenAtConstructionStillRejectsVoidHosts() {
    assertThatIllegalStateException().isThrownBy(() -> DocumentElement.of(br(), span("Invalid")));
  }

  @Test
  void eachWrapCapturesTheCurrentHostAndLeavesChildObjectsAndLateContentLive() {
    var child = span("Shared");
    var host = div(child).title("First").fontSize(px(13));
    var late = new StringBuilder();
    var first =
        DocumentElement.of(host)
            .child(Documents.late(_ -> span(late.toString())))
            .child(span("Last"));
    host.title("Second").fontSize(px(27)).child(span("Added"));
    var second = DocumentElement.of(host);
    child.text(" edit");
    late.append("Late");

    var page = renderDocumentMain(first, second);
    var before = page.element("div[title=First]");
    var after = page.element("div[title=Second]");
    assertThat(before.select("span").eachText()).containsExactly("Shared edit", "Late", "Last");
    assertThat(after.select("span").eachText()).containsExactly("Shared edit", "Added");
    assertThat(page.ruleOf(before)).contains("font-size:13px");
    assertThat(page.ruleOf(after)).contains("font-size:27px");
  }

  @Test
  void conversionAndWrappingKeepBoundReferencesButIsolateLaterEditsInBothDirections() {
    var host = div().id(ElementRef.page("section"));
    var link = a(host.ref(), "Jump");
    var converted = host.toTagElement().title("Converted");
    var wrapped = DocumentElement.of(host);
    host.id(ElementRef.page("later"));
    assertThat(renderDocumentMain(link, converted).element("#section"))
        .hasAttribute("title", "Converted");
    var page = renderDocumentMain(link, wrapped);
    assertThat(page.element("a")).hasAttribute("href", "#section");
    assertThat(page.element("#section")).doesNotHaveAttribute("title");
  }

  @Test
  void aTriggerKeepsItsDeferredTargetAcrossIndependentWraps() {
    var drawer = Drawer.of("Navigation").body(span("Links"));
    var trigger = drawer.triggerButton("Open");
    var first = DocumentElement.of(trigger);
    var second = DocumentElement.of(trigger.disabled());
    var page = renderDocumentMain(first, second, Documents.deferred(drawer));
    var buttons = page.elements("main button");
    assertThat(buttons).hasSize(2);
    assertThat(buttons.getFirst()).doesNotHaveAttribute("disabled");
    assertThat(buttons.getLast()).hasAttribute("disabled");
    for (var button : buttons) {
      assertThat(page.target(button, "commandfor")).isSameAs(page.element("dialog"));
    }
  }
}
