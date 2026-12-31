package dev.nthings.site.examples;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.assertj.core.api.Assertions.tuple;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Examples")
class ExamplesTest {
  private static final Codebase CODEBASE =
      new Codebase(
          Map.of(
              "kettle/src/main/java/org/tea/Kettle.java",
              """
              package org.tea;

              import java.util.List;
              import java.util.function.Consumer;

              /// Heats water for a [Cup]. It has a lid.
              public final class Kettle<T extends Cup> implements AutoCloseable {
                /// The most degrees.
                public static final int MOST = 100;

                /// Opens a `kettle`.
                public static Kettle<Cup> open() {
                  return new Kettle<>();
                }

                /** Heats to {@code degrees} &amp; {@linkplain #close() stops}. Then waits. */
                public Kettle<T> heat(int degrees, String... notes) {
                  return this;
                }

                /// Pours every cup.
                @Deprecated
                public Kettle<T> pour(Consumer<? super T> each) {
                  return this;
                }

                @Override
                public void close() {}

                // Only the build of the project has this type.
                static org.missing.Type generated;
              }
              """,
              "kettle/src/main/java/org/tea/Cup.java",
              """
              package org.tea;

              /// Holds tea.
              ///
              /// @param size how much it holds. At least one.
              /// @param owner who drinks
              public record Cup(int size, String owner) {}
              """,
              "kettle/src/main/java/module-info.java",
              "/// Everything for tea.\nmodule org.tea {}",
              "kettle/src/test/java/org/tea/docs/Kitchen.java",
              """
              package org.tea.docs;

              public abstract class Kitchen {
                public final Guest guest = new Guest("Ana");

                public abstract void run();

                public record Guest(String name) {
                  public org.tea.Cup cup() {
                    return new org.tea.Cup(1, name);
                  }
                }
              }
              """));

  private static final Examples.Surroundings SURROUNDINGS =
      new Examples.Surroundings(
          Path.of("tea.java"),
          """
          import java.time.Duration;
          import org.tea.*;
          class Surroundings {
            Kettle<Cup> kettle;
          }
          class HotWater extends Surroundings {
            Cup kettle;
          }
          """);

  private static Examples compile(Example... examples) {
    return Examples.compile(
        "tea/docs",
        List.of(examples),
        CODEBASE,
        SURROUNDINGS,
        Map.of("Kettle", "kettle.md#open"),
        "https://example.com/blob/abc/");
  }

  /// The names in `code` and what they stand for, as the only example of a page.
  private static List<Mark> marks(String code) {
    return Objects.requireNonNull(compile(new Example("page", 3, code)).marks("page", 3));
  }

  private static Card card(String code, String name) {
    return marks(code).stream()
        .filter(mark -> code.substring(mark.start(), mark.end()).equals(name))
        .map(Mark::card)
        .findFirst()
        .orElseThrow();
  }

  private static String text(Card card) {
    var text = new StringBuilder();
    card.about()
        .forEach(
            piece -> text.append(piece.code() ? "`" + piece.content() + "`" : piece.content()));
    return text.toString();
  }

  @Test
  @DisplayName("every name that is not made up by the example is marked where it stands")
  void marksNames() {
    var code =
        """
        import org.tea.Kettle;

        // Kettle in a comment
        var open = Kettle.open()
                .pour(cup -> System.out.println("Kettle" + cup.size()));
        """;

    assertThat(marks(code))
        .extracting(mark -> code.substring(mark.start(), mark.end()))
        .containsExactly(
            "Kettle", "open", "Kettle", "open", "pour", "cup", "System", "out", "println", "cup",
            "size");
  }

  @Test
  @DisplayName("a type tells its package, its declaration, one sentence, its guide and its source")
  void describesTypes() {
    var card = card("Kettle.open();", "Kettle");

    assertThat(card.kind()).isEqualTo("class");
    assertThat(card.home()).isEqualTo("org.tea");
    assertThat(card.signature()).isEqualTo("class Kettle<T extends Cup>");
    assertThat(text(card)).isEqualTo("Heats water for a `Cup`.");
    assertThat(card.guide()).isEqualTo("kettle.md#open");
    assertThat(card.reference())
        .isEqualTo(
            new Card.Reference(
                "https://example.com/blob/abc/kettle/src/main/java/org/tea/Kettle.java#L7",
                "Kettle.java, line 7"));
  }

  @Test
  @DisplayName("a member has the types that the example gives it")
  void describesMembers() {
    var code = "Kettle.open().heat(Kettle.MOST, \"a\").pour(cup -> {}).close();";

    assertThat(card(code, "open").kind()).isEqualTo("static method");
    assertThat(card(code, "open").signature()).isEqualTo("static Kettle<Cup> open()");
    assertThat(card(code, "heat").signature())
        .isEqualTo("Kettle<Cup> heat(int degrees, String... notes)");
    assertThat(text(card(code, "heat"))).isEqualTo("Heats to `degrees` & stops.");
    assertThat(card(code, "pour").signature())
        .isEqualTo("Kettle<Cup> pour(Consumer<? super Cup> each)");
    assertThat(Objects.requireNonNull(card(code, "pour").reference()).url()).endsWith("#L23");
    assertThat(card(code, "MOST").kind()).isEqualTo("constant");
    assertThat(card(code, "MOST").signature()).isEqualTo("static int MOST");
    assertThat(card(code, "cup").kind()).isEqualTo("parameter");
    assertThat(text(card(code, "cup"))).isEqualTo("`Cup`: Holds tea.");
  }

  @Test
  @DisplayName("a wildcard whose bound names itself is a question mark")
  void describesSelfTypes() {
    var examples =
        compile(
            new Example("page", 1, "interface Order<T extends Order<T>> { T rush(); }"),
            new Example("page", 5, "void ship(Order<?> order) {\n  order.rush().rush();\n}"));

    assertThat(examples.marks("page", 5))
        .extracting(mark -> mark.card().signature())
        .endsWith("Order<?> rush()");
  }

  @Test
  @DisplayName("a record component and an undocumented method borrow their description")
  void borrowsDescriptions() {
    assertThat(text(card("new Cup(1, null).size()", "size"))).isEqualTo("how much it holds.");
    assertThat(text(card("Kettle.open().close();", "close")))
        .startsWith("Closes this resource, relinquishing any underlying resources");
  }

  @Test
  @DisplayName("a name of Java leads to its documentation")
  void describesJava() {
    var code = "java.time.Duration.ofSeconds(5, 1);";

    assertThat(card(code, "ofSeconds").signature())
        .isEqualTo("static Duration ofSeconds(\n    long seconds,\n    long nanoAdjustment)");
    assertThat(text(card(code, "ofSeconds"))).startsWith("Obtains a `Duration` representing");
    assertThat(Objects.requireNonNull(card(code, "ofSeconds").reference()).url())
        .endsWith("/docs/api/java.base/java/time/Duration.html#ofSeconds(long,long)");
  }

  @Test
  @DisplayName("statements, members, types and one expression all compile")
  void acceptsShapes() {
    for (var code :
        List.of(
            "kettle.heat(1);",
            "@Override\npublic String toString() {\n  return \"\" + kettle;\n}",
            "public class Tea {\n  Cup cup;\n}\n\nenum Kind { GREEN }",
            "kettle.heat(1) // no semicolon")) {
      assertThat(marks(code)).as(code).isNotEmpty();
    }
  }

  @Test
  @DisplayName("an example uses the imports and types of the ones before it on its page")
  void sharesPages() {
    var pot = "import java.time.Duration;\n\nrecord Pot(Duration time) {}";
    var examples =
        compile(
            new Example("page", 1, pot),
            new Example("page", 9, "new Pot(Duration.ZERO);"),
            new Example("page", 20, "record Pot(int size) {}"),
            new Example("page", 30, "new Pot(1);"),
            new Example("other", 1, "record Pot(String name) {}"));

    assertThat(examples.marks("page", 9))
        .extracting(mark -> mark.card().signature())
        .containsExactly("class Duration", "static Duration ZERO");
    assertThat(examples.marks("page", 2)).isNull();
    assertThatIllegalStateException()
        .isThrownBy(() -> compile(new Example("a", 1, pot), new Example("b", 5, "new Pot(null);")))
        .withMessageContaining("tea/docs/b.md:5: cannot find symbol, symbol: class Pot");
  }

  @Test
  @DisplayName("a page can mean something else by a name that comes from outside its examples")
  void readsSurroundings() {
    var examples =
        compile(
            new Example("page", 1, "kettle.heat(1);"),
            new Example("hot-water", 1, "kettle.size();"));

    assertThat(Objects.requireNonNull(examples.marks("page", 1)).getFirst().card())
        .extracting(Card::kind, Card::home, Card::signature)
        .containsExactly("variable", "outside this example", "Kettle<Cup> kettle");
    assertThat(Objects.requireNonNull(examples.marks("hot-water", 1)).getFirst().card().signature())
        .isEqualTo("Cup kettle");
  }

  @Test
  @DisplayName("an example can use the imports of its surroundings without showing them")
  void sharesImportsOfSurroundings() {
    assertThat(card("Duration.ZERO.toDays();", "Duration").home()).isEqualTo("java.time");
  }

  @Test
  @DisplayName("the tests of the project can declare what its examples take for granted")
  void readsTests() {
    var kitchen =
        new Examples.Surroundings(
            Path.of("tea.java"),
            "class Surroundings extends org.tea.docs.Kitchen { public void run() {} }");
    var code = "var guests = java.util.List.of(guest);\nguests.getFirst().cup();";
    var marks =
        Examples.compile(
                "tea/docs", List.of(new Example("page", 1, code)), CODEBASE, kitchen, Map.of(), "")
            .marks("page", 1);

    assertThat(Objects.requireNonNull(marks))
        .extracting(Mark::card)
        .filteredOn(card -> !card.home().startsWith("java") && !card.home().equals("List"))
        .extracting(Card::home, Card::signature, ExamplesTest::text)
        .containsExactly(
            tuple("outside this example", "Guest guest", ""),
            tuple("outside this example", "Cup cup()", "`Cup`: Holds tea."));
  }

  @Test
  @DisplayName("a module that an example requires is one of the project or of Java")
  void readsDirectives() {
    var code = "requires java.sql;\nrequires transitive org.tea;";
    var mark = marks(code).getFirst();

    assertThat(marks(code)).hasSize(1);
    assertThat(code.substring(mark.start(), mark.end())).isEqualTo("org.tea");
    assertThat(mark.card())
        .extracting(Card::kind, Card::signature, ExamplesTest::text)
        .containsExactly("module", "module org.tea", "Everything for tea.");
    assertThat(Objects.requireNonNull(mark.card().reference()).url())
        .isEqualTo("https://example.com/blob/abc/kettle/src/main/java/module-info.java#L2");
    assertThatIllegalStateException()
        .isThrownBy(() -> compile(new Example("a", 4, "requires org.tea;\nrequires org.coffee;")))
        .withMessageContaining("tea/docs/a.md:5: module not found: org.coffee");
  }

  @Test
  @DisplayName("a mistake shows what the compiler says about it")
  void describesMistakes() {
    var code = "kettle.heat(); // no\nCup cup = Kettle.open();\nint size = \"a b\";";
    var examples = compile(new Example("page", 1, code, false));

    assertThat(Objects.requireNonNull(examples.marks("page", 1)))
        .filteredOn(mark -> mark.card().isMistake())
        .extracting(
            mark -> code.substring(mark.start(), mark.end()),
            mark -> mark.card().signature().lines().findFirst().orElseThrow())
        .containsExactly(
            tuple("heat", "method heat in class Kettle<T> cannot be applied to given types;"),
            tuple("open", "incompatible types: Kettle<Cup> cannot be converted to Cup"),
            tuple("\"a b\"", "incompatible types: String cannot be converted to int"));
  }

  @Test
  @DisplayName("a mistake that compiles or has a wrong name stops the build")
  void rejectsWrongMistakes() {
    assertThatIllegalStateException()
        .isThrownBy(() ->
            compile(
                new Example("one", 4, "kettle.heat(true);\nkettle.heat(1);", false),
                new Example("two", 7, "kettle.boil();", false)))
        .withMessageContaining("tea/docs/one.md:5: this compiles, but is shown as a mistake")
        .withMessageContaining("tea/docs/two.md:7: cannot find symbol");
  }

  @Test
  @DisplayName("examples that do not compile are reported together, with their files and lines")
  void reportsErrors() {
    assertThatIllegalStateException()
        .isThrownBy(() ->
            compile(
                new Example("one", 10, "import java.util.List;\n\nkettle\n    .boil(1);"),
                new Example("two", 4, "kettle.heat(true);"),
                new Example("three", 7, "kettle.heat(;"),
                new Example("four", 1, "kettle.heat(1);")))
        .satisfies(error -> {
          var lines = Arrays.asList(Objects.requireNonNull(error.getMessage()).split("\n"));
          assertThat(new ArrayList<>(lines))
              .satisfiesExactly(
                  first -> assertThat(first).isEqualTo("These examples do not compile:"),
                  one -> assertThat(one).startsWith("tea/docs/one.md:13: cannot find symbol, "),
                  three -> assertThat(three).isEqualTo("tea/docs/three.md:7: not Java"),
                  two -> assertThat(two).startsWith("tea/docs/two.md:4: ").contains("boolean"));
        });
  }

  @Test
  @DisplayName("an error in the surroundings names their file")
  void reportsSurroundings() {
    var broken =
        new Examples.Surroundings(Path.of("tea.java"), "\nclass Surroundings {\n  Pot pot;\n}");

    assertThatIllegalStateException()
        .isThrownBy(() ->
            Examples.compile(
                "tea/docs",
                List.of(new Example("page", 1, "int a = 1;")),
                CODEBASE,
                broken,
                Map.of(),
                ""))
        .withMessageContaining("tea.java:3: cannot find symbol, symbol: class Pot");
  }
}
