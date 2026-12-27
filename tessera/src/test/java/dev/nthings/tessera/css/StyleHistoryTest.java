package dev.nthings.tessera.css;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import dev.nthings.tessera.diagnostic.StyleRule;
import dev.nthings.tessera.diagnostic.StyleRule.Declaration;
import dev.nthings.tessera.internal.css.CssAccess;
import java.util.List;
import java.util.Objects;
import org.junit.jupiter.api.Test;

class StyleHistoryTest {
  private static final CssAccess.Uses UNUSED =
      new CssAccess.Uses() {
        @Override
        public void keyframes(String rule) {}

        @Override
        public void theme(Theme theme) {}
      };

  private static CssAccess.Body body(Declarations style) {
    return Objects.requireNonNull(CssAccess.get().element(style, UNUSED));
  }

  @Test
  void inspectingDoesNotChangeOutputOrRegisterEmptyConditions() {
    StyleBlock block =
        s ->
            s.fontWeight(500)
                .fontWeight(600)
                .on(State.DISABLED, d -> d.opacity(0.5))
                .on(State.HOVER, h -> h.underline())
                .on(State.ACTIVE, _ -> {});
    var plain = body(new Declarations().styles(block));
    var inspected = CssAccess.get().inspect(() -> body(new Declarations().styles(block)));
    assertThat(plain.rules()).isEmpty();
    assertThat(inspected.hash()).isEqualTo(plain.hash());
    assertThat(inspected.css().get()).isEqualTo(plain.css().get());
    assertThat(inspected.rules())
        .extracting(StyleRule::path)
        .containsExactly(
            List.of(), List.of(State.HOVER.prelude()), List.of(State.DISABLED.prelude()));
    var weight = inspected.rules().getFirst().declarations().getFirst();
    assertThat(weight.value()).isEqualTo("600");
    assertThat(weight.replaced()).extracting(Declaration::value).containsExactly("500");
  }

  @Test
  void mergesKeepCoveredLonghandsAndNamedPropertiesWithoutMutatingTheirOrigin() {
    var old = new Declarations().pt(CssLength.px(3));
    var key = CustomProperty.named("offset");
    var snapshot =
        CssAccess.get()
            .inspect(() -> {
              var preset =
                  new Declarations()
                      .pb(CssLength.px(5))
                      .py(CssLength.px(9))
                      .customProperty(key, CssNumber.of(2));
              old.customProperty(key, CssNumber.of(1)).mergeFrom(preset);
              assertThat(body(preset).rules().getFirst().declarations().getLast().replaced())
                  .isEmpty();
              return body(old);
            });
    old.py(CssLength.zero());
    var declarations = snapshot.rules().getFirst().declarations();
    assertThat(declarations.getFirst().replaced())
        .extracting(Declaration::property)
        .containsExactly("padding-block-start", "padding-block-end");
    assertThat(declarations.getLast().replaced())
        .extracting(Declaration::value)
        .containsExactly("1");
    assertThat(body(old).rules()).isEmpty();
  }

  @Test
  void nestedInspectionsAndFailuresRestoreThePreviousHistory() {
    var access = CssAccess.get();
    access.inspect(() -> {
      var style = new Declarations().opacity(1).opacity(0.5);
      assertThatIllegalArgumentException()
          .isThrownBy(() ->
              access.inspect(() -> {
                assertThat(body(style).rules().getFirst().declarations().getFirst().replaced())
                    .isEmpty();
                throw new IllegalArgumentException("stop");
              }));
      assertThat(body(style).rules().getFirst().declarations().getFirst().replaced()).hasSize(1);
      return style;
    });
  }
}
