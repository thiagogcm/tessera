package dev.nthings.tessera.browser;

import static dev.nthings.tessera.core.Elements.div;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.argumentSet;

import dev.nthings.tessera.components.Button;
import dev.nthings.tessera.components.Card;
import dev.nthings.tessera.components.Field;
import dev.nthings.tessera.components.Select;
import dev.nthings.tessera.components.ThemeContrast;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.InputType;
import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.diagnostic.Diagnostic;
import dev.nthings.tessera.internal.css.StyleSheet;
import dev.nthings.tessera.internal.engine.LinkedNode;
import dev.nthings.tessera.internal.live.ViewException;
import dev.nthings.tessera.internal.live.ViewRenderer;
import dev.nthings.tessera.internal.live.ViewSnapshot;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

@DisplayName("Live bindings")
class LiveBindingsTest {

  /// Renders `content` as a mounted view with page-level ids, outside a browser.
  private static ViewSnapshot<LiveBehavior> render(LiveContent content) {
    return ViewRenderer.<LiveContext, LiveBehavior>render(
        _ -> LiveTree.capture(content),
        "",
        new StyleSheet(),
        base -> new RootContext(base, null),
        LiveBehavior::validate,
        ThemeContrast::check);
  }

  /// The rules a render of `content` reports; fails if it renders.
  private static List<String> rules(LiveContent content) {
    try {
      render(content);
    } catch (ViewException failure) {
      return failure.diagnostics().stream().map(Diagnostic::rule).toList();
    }
    throw new AssertionError("Expected reported diagnostics but the render succeeded");
  }

  private static LiveElement labelled(LiveElement control) {
    return LiveElement.of(Elements.label()).text("Field").child(control);
  }

  @Test
  void liveFieldRetainsTheSelectsOwnRulesAlongsideBindings() {
    var size =
        Select.of("size")
            .option("s", "Small")
            .scopeStyles(Select.OPTION.styles(s -> s.fontWeight(675)));
    var field = LiveField.of(Field.of("Size", size), input -> input.bindValue("s"));
    assertThat(render(field).styleRules())
        .extracting(StyleSheet.Rule::css)
        .anySatisfy(css -> assertThat(css).contains(":scope option", "font-weight:675"));
  }

  @Test
  void renderingAgainReadsSharedChildrenButOnlyRewrappingReadsHostEdits() {
    var child = Elements.span("Shared").title("Original");
    var host = div(child).title("Before").live(s -> s.opacity(0.5));
    var wrapped = LiveElement.of(host).child(Elements.span("Tail").title("Tail"));
    assertThat(tags(render(wrapped).roots()).map(t -> t.attributes().get("title")))
        .containsExactly("Before", "Original", "Tail");

    child.title("Edited");
    host.title("After").live(s -> s.opacity(0.8)).child(Elements.span("Added").title("Added"));
    var again = tags(render(wrapped).roots()).toList();
    var fresh = tags(render(LiveElement.of(host)).roots()).toList();
    assertThat(again)
        .extracting(t -> t.attributes().get("title"))
        .containsExactly("Before", "Edited", "Tail");
    assertThat(fresh)
        .extracting(t -> t.attributes().get("title"))
        .containsExactly("After", "Edited", "Added");
    assertThat(again.getFirst().liveProperties()).containsValue("0.5");
    assertThat(fresh.getFirst().liveProperties()).containsValue("0.8");
  }

  @Test
  void liveChildrenKeepStreamOrder() {
    var labels = IntStream.range(0, 128).mapToObj(Integer::toString).toList();
    var parent =
        LiveElement.of(div())
            .children(
                labels.parallelStream()
                    .map(label -> LiveElement.of(Elements.span(label).title(label))));
    assertThat(tags(render(parent).roots()).skip(1).map(tag -> tag.attributes().get("title")))
        .containsExactlyElementsOf(labels);
  }

  static Stream<Arguments> incompatibleHosts() {
    return Stream.of(
        argumentSet("value on a div", LiveElement.of(div()).bindValue("text"), "control-value"),
        argumentSet(
            "value on a file input",
            LiveElement.of(Elements.input(InputType.FILE)).bindValue("path"),
            "control-value"),
        argumentSet(
            "value on a checkbox",
            LiveElement.of(Elements.input(InputType.CHECKBOX)).bindValue("on"),
            "control-value"),
        argumentSet(
            "value on a hidden input",
            LiveElement.of(Elements.input(InputType.HIDDEN)).bindValue("token"),
            "control-value"),
        argumentSet(
            "value on a multiple select",
            LiveElement.of(Elements.select().boolAttr("multiple")).bindValue("a"),
            "control-value"),
        argumentSet(
            "checked on a text input",
            LiveElement.of(Elements.input(InputType.TEXT)).onCheckedChange(_ -> {}),
            "control-checked"),
        argumentSet(
            "checked on a textarea",
            LiveElement.of(Elements.textarea()).bindChecked(false),
            "control-checked"),
        argumentSet(
            "selection on a single select",
            LiveElement.of(Elements.select()).bindSelectedValues(),
            "control-selection"),
        argumentSet(
            "selection changes on a single select",
            LiveElement.of(Elements.select()).onSelectedValuesChange(_ -> {}),
            "control-selection"));
  }

  @ParameterizedTest
  @MethodSource("incompatibleHosts")
  @DisplayName("controlled properties on an incompatible native host are reported")
  void controlledPropertiesRejectIncompatibleHosts(LiveElement control, String rule) {
    assertThat(rules(labelled(control))).containsExactly(rule);
  }

  static Stream<LiveElement> compatibleHosts() {
    return Stream.of(
        LiveElement.of(Elements.input(InputType.TEXT)).bindValue("").onValueChange(_ -> {}),
        LiveElement.of(Elements.textarea()).bindValue("Notes"),
        LiveElement.of(Elements.input(InputType.CHECKBOX)).bindChecked(false),
        LiveElement.of(Elements.input(InputType.RADIO)).bindChecked(true).onCheckedChange(_ -> {}),
        LiveElement.of(Elements.select()).bindValue("a"),
        LiveElement.of(Elements.select().boolAttr("multiple")).bindSelectedValues(List.of()));
  }

  @ParameterizedTest
  @MethodSource("compatibleHosts")
  @DisplayName("controlled properties on a compatible native host render")
  void controlledPropertiesRenderOnCompatibleHosts(LiveElement control) {
    render(labelled(control));
  }

  @Test
  @DisplayName("composed live content keeps its handlers inside portable components")
  void composesLiveContent() {
    var clicked = LiveElement.of(Button.of("Cancel")).onClick(() -> {});
    var content =
        Live.compose(at ->
            Card.of("Order")
                .scopeId("order")
                .body(
                    at.place(
                        Live.compose(
                            inner -> div().children(inner.place(clicked), Elements.p("Open"))))));

    var clickable =
        tags(render(content).roots())
            .filter(tag -> !LiveBehavior.bindings(tag).events().isEmpty())
            .toList();
    assertThat(clickable).hasSize(1);
    assertThat(clickable.getFirst().tag().tagName()).isEqualTo("button");
  }

  private static Stream<LinkedNode.Tag<LiveBehavior>> tags(List<LinkedNode<LiveBehavior>> nodes) {
    return nodes.stream()
        .flatMap(node ->
            switch (node) {
              case LinkedNode.Tag<LiveBehavior> tag ->
                  Stream.concat(Stream.of(tag), tags(tag.children()));
              case LinkedNode.Group<LiveBehavior> group -> tags(group.children());
              case LinkedNode.Text<LiveBehavior> _, LinkedNode.Special<LiveBehavior> _ ->
                  Stream.empty();
            });
  }

  @Test
  @DisplayName("a place used in a later composition is reported")
  void reportsForeignPlacement() {
    var leaked = new ArrayList<IntoElement>();
    Live.compose(at -> {
      leaked.add(at.place(LiveContent.of(div())));
      return div();
    });

    assertThat(rules(Live.compose(_ -> div().child(leaked.getFirst()))))
        .containsExactly("foreign-placement");
  }
}
