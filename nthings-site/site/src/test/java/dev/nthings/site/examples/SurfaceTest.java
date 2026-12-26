package dev.nthings.site.examples;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Public types")
class SurfaceTest {
  private static final Codebase CODEBASE =
      new Codebase(
          Map.of(
              "tea/src/main/java/module-info.java",
              """
              module org.tea {
                exports org.tea;
                exports org.tea.internal to org.tea.shop;
              }
              """,
              "tea/src/main/java/org/tea/package-info.java",
              "/// Everything for tea. And more.\npackage org.tea;",
              "tea/src/main/java/org/tea/Drink.java",
              """
              package org.tea;

              /// What a [Cup] holds.
              public sealed interface Drink permits Drink.Tea, Drink.Water, org.tea.internal.Secret {
                /// How hot it is.
                int degrees();

                /// Tea.
                ///
                /// @param leaves what it is made of. Never empty.
                record Tea(String leaves, int degrees, int a, int b, int c, int d, int e)
                    implements Drink {
                  public Tea {
                    leaves = leaves.strip();
                  }

                  /// Tea of `leaves`.
                  public static Tea of(String leaves) {
                    return new Tea(leaves, 90, 0, 0, 0, 0, 0);
                  }

                  @Override
                  public String toString() {
                    return leaves;
                  }
                }

                /// Water.
                enum Water implements Drink {
                  /// From the tap.
                  TAP;

                  static final int HIDDEN = 1;

                  @Override
                  public int degrees() {
                    return 20;
                  }
                }
              }
              """,
              "tea/src/main/java/org/tea/Kitchen.java",
              "package org.tea;\n\nclass Kitchen {}",
              "tea/src/main/java/org/tea/internal/Secret.java",
              "package org.tea.internal;\n\npublic record Secret(int degrees) implements org.tea.Drink {}",
              "tea/src/test/java/org/tea/DrinkTest.java",
              "package org.tea;\n\npublic class DrinkTest {}"));

  private static final Surface SURFACE =
      Surface.of(CODEBASE, Map.of("Drink", "drinks.md"), "https://example.com/blob/abc/");

  private static Surface.Type type(String name) {
    return SURFACE.packages().getFirst().types().stream()
        .filter(type -> type.name().equals(name))
        .findFirst()
        .orElseThrow();
  }

  private static String text(List<Card.Text> about) {
    return about.stream().map(Card.Text::content).collect(Collectors.joining());
  }

  @Test
  @DisplayName("only public types of packages that every module can read are there")
  void readsExports() {
    assertThat(SURFACE.packages())
        .singleElement()
        .satisfies(tea -> {
          assertThat(tea.name()).isEqualTo("org.tea");
          assertThat(tea.module()).isEqualTo("org.tea");
          assertThat(text(tea.about())).isEqualTo("Everything for tea.");
          assertThat(tea.types())
              .extracting(Surface.Type::name)
              .containsExactly("Drink", "Drink.Tea", "Drink.Water");
        });
  }

  @Test
  @DisplayName("a type leads to the public types it belongs with, its guide and its line")
  void relatesTypes() {
    var drink = type("Drink");

    assertThat(drink.permits()).containsExactly("org.tea.Drink.Tea", "org.tea.Drink.Water");
    assertThat(type("Drink.Tea").parents()).containsExactly("org.tea.Drink");
    assertThat(drink.card().signature()).isEqualTo("sealed interface Drink");
    assertThat(drink.card().guide()).isEqualTo("drinks.md");
    assertThat(drink.card().reference())
        .isEqualTo(
            new Card.Reference(
                "https://example.com/blob/abc/tea/src/main/java/org/tea/Drink.java#L4",
                "Drink.java, line 4"));
  }

  @Test
  @DisplayName("a record lists every component, and as a member only what has more to tell")
  void readsRecords() {
    var tea = type("Drink.Tea");

    assertThat(tea.card().signature()).contains("String leaves,", "int e)");
    assertThat(tea.members())
        .extracting(Card::signature, card -> text(card.about()))
        .containsExactlyInAnyOrder(
            tuple("String leaves()", "what it is made of."),
            tuple("int degrees()", "How hot it is."),
            tuple("static Drink.Tea of(String leaves)", "Tea of leaves."));
  }

  @Test
  @DisplayName("an enum has its constants and methods, without those that the compiler adds")
  void readsEnums() {
    assertThat(type("Drink.Water").members())
        .extracting(Card::signature)
        .containsExactly("Drink.Water.TAP", "int degrees()");
  }

  @Test
  @DisplayName("code without modules offers nothing that the site could name")
  void needsModules() {
    var code = new Codebase(Map.of("src/main/java/a/A.java", "package a;\n\npublic class A {}"));

    assertThat(Surface.of(code, Map.of(), "")).isEqualTo(Surface.NONE);
  }
}
