package dev.nthings.tessera.browser;

import static dev.nthings.tessera.core.Elements.div;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.params.provider.Arguments.argumentSet;

import dev.nthings.tessera.browser.event.ControlEvent;
import dev.nthings.tessera.browser.event.ControlState;
import dev.nthings.tessera.browser.event.Events;
import dev.nthings.tessera.components.Button;
import dev.nthings.tessera.components.Card;
import dev.nthings.tessera.components.Field;
import dev.nthings.tessera.components.Select;
import dev.nthings.tessera.core.Content;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.InputType;
import dev.nthings.tessera.diagnostic.Diagnostic;
import dev.nthings.tessera.internal.authoring.BackendContent;
import dev.nthings.tessera.internal.css.StyleSheet;
import dev.nthings.tessera.internal.engine.LinkedNode;
import dev.nthings.tessera.internal.mount.LiveBehavior;
import dev.nthings.tessera.internal.mount.ViewException;
import dev.nthings.tessera.internal.mount.ViewSnapshot;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

@DisplayName("Live bindings")
class LiveBindingsTest {

  /// Renders `content` as a mounted view with page-level ids, outside a browser.
  private static ViewSnapshot render(Content content) {
    return new LivePass(
            "",
            new StyleSheet(),
            () -> {
              throw new AssertionError("Expansion attempted to access the DOM");
            })
        .render(_ -> content);
  }

  /// The rules a render of `content` reports; fails if it renders.
  private static List<String> rules(Content content) {
    try {
      render(content);
    } catch (ViewException failure) {
      return failure.diagnostics().stream().map(Diagnostic::rule).toList();
    }
    throw new AssertionError("Expected reported diagnostics but the render succeeded");
  }

  private static Content labelled(Content control) {
    return Elements.label().text("Field").child(control);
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
    assertThat(tags(wrapped).map(t -> t.attributes().get("title")))
        .containsExactly("Before", "Original", "Tail");

    child.title("Edited");
    host.title("After").live(s -> s.opacity(0.8)).child(Elements.span("Added").title("Added"));
    var again = tags(wrapped).toList();
    var fresh = tags(LiveElement.of(host)).toList();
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
  void reportsUnsupportedContentAtItsOwningComponent() {
    BackendContent document = () -> "Page script";
    var notice = Card.of("Notice").scopeId("notice").body(document);
    var failed = assertThrows(ViewException.class, () -> render(notice));
    assertThat(failed.diagnostics())
        .singleElement()
        .satisfies(problem -> {
          assertThat(problem.rule()).isEqualTo("document-only-content");
          assertThat(problem.location().components()).containsExactly("card[notice]");
        });
  }

  static Stream<Arguments> incompatibleHosts() {
    return Stream.of(
        argumentSet(
            "multiple selection observer alongside a value binding",
            LiveElement.of(
                    Elements.input(InputType.TEXT).ariaLabel("Title").bindValue("A", _ -> {}))
                .onSelectedValuesChange(_ -> {}),
            "control-selection"),
        argumentSet(
            "competing value bindings",
            LiveElement.of(
                    Elements.input(InputType.TEXT).ariaLabel("Title").bindValue("A", _ -> {}))
                .bindValue("B"),
            "control-value"),
        argumentSet(
            "competing checked bindings",
            LiveElement.of(
                    Elements.input(InputType.CHECKBOX)
                        .ariaLabel("Enabled")
                        .bindChecked(true, _ -> {}))
                .bindChecked(false),
            "control-checked"),
        argumentSet("value on a div", LiveElement.of(div()).bindValue("text"), "control-value"),
        argumentSet(
            "an element's own value on a checkbox",
            Elements.input(InputType.CHECKBOX).bindValue("on", _ -> {}),
            "control-value"),
        argumentSet(
            "an element's own checked state on a text input",
            Elements.input(InputType.TEXT).bindChecked(true, _ -> {}),
            "control-checked"),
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
  void controlledPropertiesRejectIncompatibleHosts(Content control, String rule) {
    assertThat(rules(labelled(control))).containsExactly(rule);
  }

  static Stream<Content> compatibleHosts() {
    return Stream.of(
        LiveElement.of(Elements.input(InputType.TEXT)).bindValue("").onValueChange(_ -> {}),
        LiveElement.of(Elements.textarea()).bindValue("Notes"),
        Elements.textarea().bindValue("Notes", _ -> {}),
        Elements.input(InputType.RADIO).bindChecked(true, _ -> {}),
        LiveElement.of(Elements.input(InputType.CHECKBOX)).bindChecked(false),
        LiveElement.of(Elements.input(InputType.RADIO)).bindChecked(true).onCheckedChange(_ -> {}),
        LiveElement.of(Elements.select()).bindValue("a"),
        LiveElement.of(Elements.select().boolAttr("multiple")).bindSelectedValues(List.of()));
  }

  @ParameterizedTest
  @MethodSource("compatibleHosts")
  @DisplayName("controlled properties on a compatible native host render")
  void controlledPropertiesRenderOnCompatibleHosts(Content control) {
    render(labelled(control));
  }

  @Test
  @DisplayName("elements keep their handlers inside portable components")
  void composesLiveContent() {
    var cancel = Button.of("Cancel").onClick(() -> {});
    var note =
        LiveElement.of(Elements.textarea().ariaLabel("Note").bindValue("Late", _ -> {}))
            .on(Events.KEYDOWN, _ -> {});
    var content =
        Card.of("Order").scopeId("order").body(div().children(cancel, Elements.p("Open"), note));

    assertThat(tags(content).filter(tag -> !LiveBehavior.bindings(tag).events().isEmpty()))
        .extracting(
            tag -> tag.tag().tagName(),
            tag -> LiveBehavior.bindings(tag).events().size(),
            tag -> LiveBehavior.bindings(tag).controls().value())
        .containsExactly(tuple("button", 1, null), tuple("textarea", 2, "Late"));
  }

  @Test
  @DisplayName("an edit reaches the element's own handler and then the one around it")
  void bothHandlersReceiveAnEdit() {
    var received = new ArrayList<String>();
    var note =
        LiveElement.of(
                Elements.textarea()
                    .ariaLabel("Note")
                    .bindValue("", text -> received.add("bound " + text)))
            .on(Events.INPUT, event -> received.add("around " + event.control().value()));
    var input =
        tags(note).flatMap(tag -> LiveBehavior.bindings(tag).events().values().stream()).toList();

    assertThat(input).hasSize(1);
    input.getFirst().handler().accept(new Edit(new ControlState("ab", false, List.of(), true)));
    assertThat(received).containsExactly("around ab");
    input.getFirst().handler().accept(new Edit(new ControlState("ac", false, List.of(), false)));
    assertThat(received).containsExactly("around ab", "bound ac", "around ac");
  }

  /// An `input` event of a control in the state `control`.
  private record Edit(ControlState control) implements ControlEvent {
    @Override
    public String type() {
      return "input";
    }

    @Override
    public void preventDefault() {}

    @Override
    public boolean defaultPrevented() {
      return false;
    }

    @Override
    public void stopPropagation() {}

    @Override
    public void stopImmediatePropagation() {}
  }

  private static Stream<LinkedNode.Tag<LiveBehavior>> tags(Content content) {
    return render(content).roots().stream().flatMap(LinkedNode::tags);
  }
}
