package dev.nthings.tessera.internal.portable;

import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.core.Elements.main;
import static dev.nthings.tessera.core.Elements.p;
import static dev.nthings.tessera.internal.portable.LinkedDom.dom;
import static dev.nthings.tessera.internal.portable.LinkedDom.page;
import static dev.nthings.tessera.internal.portable.LinkedDom.semantics;
import static dev.nthings.tessera.support.Snapshots.render;
import static dev.nthings.tessera.support.Snapshots.styleRules;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import dev.nthings.tessera.components.Card;
import dev.nthings.tessera.components.Field;
import dev.nthings.tessera.components.Forms;
import dev.nthings.tessera.components.StepList;
import dev.nthings.tessera.core.Component;
import dev.nthings.tessera.core.Content;
import dev.nthings.tessera.core.InputType;
import dev.nthings.tessera.core.Scope;
import dev.nthings.tessera.core.StateKey;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.core.ViewContext;
import dev.nthings.tessera.css.State;
import dev.nthings.tessera.css.Tokens;
import dev.nthings.tessera.internal.css.StyleSheet;
import dev.nthings.tessera.page.CompilationException;
import dev.nthings.tessera.support.Diagnostics;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Render isolation")
class RenderIsolationTest {
  private static final StateKey<AtomicInteger> COUNTER =
      StateKey.of("counter", AtomicInteger.class, AtomicInteger::new);

  /// A portable component that numbers itself through expansion state.
  private record Numbered() implements Component {
    @Override
    public Content expand(ViewContext context) {
      return p().text(Integer.toString(context.state(COUNTER).incrementAndGet()));
    }
  }

  @Test
  @DisplayName("a turn reusing the previous turn's stylesheet emits exactly the rules it registers")
  void reusedStylesheetsEmitOnlyTheirOwnRules() {
    var shared = div().p(Tokens.SPACE_2).on(State.HOVER, s -> s.bg(Tokens.SURFACE_SUBTLE));
    var first = main().children(shared, p().text("Gone").m(Tokens.SPACE_4));
    var second = main().children(shared, p().text("New").gap(Tokens.SPACE_3));

    var reusing = render(second, "root", render(first, "root").styles());

    assertThat(styleRules(reusing))
        .containsExactlyElementsOf(styleRules(render(second, "root")))
        .noneMatch(rule -> rule.contains("margin"));
  }

  @Test
  @DisplayName("a component scope reused over several turns emits its rules only while placed")
  void reusedScopesFollowTheirComponents() {
    var card = Card.of("Tides");
    var both = main().children(StepList.of("Pack", "Sail"), card);
    var one = main().child(card);

    var styles = new StyleSheet();
    for (var content : List.of(both, one, one, both)) {
      var turn = render(content, "root", styles);
      assertThat(styleRules(turn))
          .hasSizeGreaterThan(1)
          .containsExactlyElementsOf(styleRules(render(content, "root")));
      styles = turn.styles();
    }
  }

  @Test
  @DisplayName("expansion state starts fresh for every render, including after a rejected one")
  void expansionStateIsPerRender() {
    var content = main().children(new Numbered(), new Numbered());
    var page = page(content);

    for (var turn = 0; turn < 2; turn++) {
      var live = dom(render(content));
      assertThat(live.select("p").eachText()).containsExactly("1", "2");
      assertThat(semantics(live)).isEqualTo(semantics(page));
    }
    Diagnostics.of(() -> render(main().children(new Numbered().key("a"), new Numbered().key("a"))));
    assertThat(dom(render(main().child(new Numbered()))).select("p").text()).isEqualTo("1");
  }

  @Test
  @DisplayName("independent renders of one component keep their reference scopes apart")
  void independentRendersKeepReferenceScopesSeparate() {
    var field = Field.of("Name", Forms.input("name", InputType.TEXT)).hint("Full name");
    var left = dom(render(field, "left"));
    var right = dom(render(field, "right"));

    assertThat(left.select("input").attr("id")).isNotEqualTo(right.select("input").attr("id"));
    for (var document : List.of(left, right)) {
      var input = document.selectFirst("input");
      assertThat(document.select("label").attr("for")).isEqualTo(input.id());
      assertThat(document.getElementById(input.attr("aria-describedby"))).isNotNull();
    }
  }

  @Test
  void aBadPriceNamesTheAffectedItemAndTheNextRenderCanRecover() {
    var failure = catchThrowable(() -> render(new Panel("catalog", new Price("TBD"))));
    assertThat(failure).isInstanceOf(NumberFormatException.class);
    assertThat(failure.getSuppressed())
        .singleElement()
        .isInstanceOfSatisfying(
            CompilationException.class,
            context ->
                assertThat(context.diagnostics())
                    .singleElement()
                    .satisfies(diagnostic ->
                        assertThat(String.join(" ", diagnostic.location().components()))
                            .contains("catalog", "catalog--price")));
    var next = dom(render(new Panel("catalog", new Price("49"))));
    assertThat(next.text()).isEqualTo("$49");
  }

  private record Panel(String scopeId, Content child) implements Scope {
    @Override
    public TagElement expand(ViewContext context) {
      return div().child(child);
    }
  }

  private record Price(String dollars) implements Scope {
    @Override
    public String scopeId() {
      return "price";
    }

    @Override
    public TagElement expand(ViewContext context) {
      return p("$" + Integer.parseInt(dollars));
    }
  }
}
