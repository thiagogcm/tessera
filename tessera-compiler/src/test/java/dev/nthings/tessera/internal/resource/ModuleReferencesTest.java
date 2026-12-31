package dev.nthings.tessera.internal.resource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.junit.jupiter.params.provider.Arguments.argumentSet;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

@DisplayName("Module references")
class ModuleReferencesTest {

  static Stream<Arguments> sources() {
    return Stream.of(
        argumentSet("a side-effect import", "import './a.js'", List.of("IMPORT ./a.js")),
        argumentSet(
            "static clauses, minified",
            "import a,{b as from}from\"./a.js\";import*as c from'./c.js'",
            List.of("IMPORT ./a.js", "IMPORT ./c.js")),
        argumentSet(
            "re-exports",
            "export * from './a.js'; export * as n from './b.js'; export { x } from './c.js';",
            List.of("IMPORT ./a.js", "IMPORT ./b.js", "IMPORT ./c.js")),
        argumentSet(
            "a local export list beside a string",
            "const x = 1; export { x }\nconst from = './a.js'",
            List.of()),
        argumentSet(
            "import attributes",
            "import data from './a.json' with { type: 'json' }",
            List.of("IMPORT ./a.json")),
        argumentSet(
            "dynamic imports",
            "await import('./a.js'); import(`./b.js`, {}); import(name); import(`./${n}.js`)",
            List.of("DYNAMIC ./a.js", "DYNAMIC ./b.js", "COMPUTED ", "COMPUTED ")),
        argumentSet(
            "a file URL",
            "new URL('./a.bin', import.meta.url); new URL(name, import.meta.url)",
            List.of("FILE ./a.bin", "COMPUTED_URL ")),
        argumentSet("other uses of import.meta", "if (import.meta.env) f()", List.of()),
        argumentSet("a method named import", "loader.import('./a.js'); a?.import(b)", List.of()),
        argumentSet(
            "a declared method named import",
            "x = { import(name) { return import(name); } }; class A { async import() {} }",
            List.of("COMPUTED ")),
        argumentSet(
            "a private method named import",
            "class A { #import(a) {} b() { this.#import('./a.js') } }",
            List.of()),
        argumentSet(
            "a block on the line after a call without a semicolon",
            "await import(name)\n{ let a }\nimport(name) // load\n{ let b }",
            List.of("COMPUTED ", "COMPUTED ")),
        argumentSet(
            "a method body on the line after its parameters",
            """
            class A extends mix(B, {})
            {
              import(a)
              { await import(b)
                { let c }
              }
              static async import(d) // load
              {}
            }
            e = { import(f)
              {} }
            """,
            List.of("COMPUTED ")),
        argumentSet(
            "a block after a call in a method of an object with a class key",
            "x = { class: 1, load() { import(name)\n{ let a } } }",
            List.of("COMPUTED ")),
        argumentSet(
            "a binding named from",
            "import { from } from './a.js'; import from from './b.js'",
            List.of("IMPORT ./a.js", "IMPORT ./b.js")),
        argumentSet(
            "comments, strings and templates",
            "// import './a.js'\n/* import './b.js' */ `import './c.js'`; \"import './d.js'\"",
            List.of()),
        argumentSet(
            "a substitution inside a template",
            "`a${await import('./a.js')}b${`${import('./b.js')}`} import './c.js'`",
            List.of("DYNAMIC ./a.js", "DYNAMIC ./b.js")),
        argumentSet(
            "quotes in regular expressions",
            "x = /['\"`]/g; if (y) /[/']/.test(z); import './a.js'",
            List.of("IMPORT ./a.js")),
        argumentSet(
            "divisions that are not regular expressions",
            "a = b / c; d = (e) / f[0] / 2; g = {} / 1; import './a.js'; h++ / 2; '/'",
            List.of("IMPORT ./a.js")));
  }

  @ParameterizedTest
  @MethodSource("sources")
  @DisplayName("references are told apart from other text")
  void findsReferences(String source, List<String> expected) {
    assertThat(ModuleReferences.of(source))
        .extracting(reference -> reference.kind() + " " + reference.specifier())
        .isEqualTo(expected);
  }

  static Stream<Arguments> positions() {
    return Stream.of(
        argumentSet("a static import", "import a from './a.js';", "'./a.js'"),
        argumentSet("a template specifier", "import(`./a.js`)", "`./a.js`"),
        argumentSet("a file", "f(new URL('./a.bin', import.meta.url))", "'./a.bin'"),
        argumentSet("a computed import", "x = import(pick(a, (b)))[0]", "import(pick(a, (b)))"),
        argumentSet(
            "a computed URL",
            "f(new URL(name(1), import.meta.url,))",
            "new URL(name(1), import.meta.url,)"),
        argumentSet("the module's own URL", "f(import.meta.url + 1)", "import.meta.url"),
        argumentSet("a quoted property", "f(import.meta['url'])", "import.meta['url']"),
        argumentSet("an optional property", "f(import.meta?.url)", "import.meta?.url"),
        argumentSet(
            "a resolver", "x = import.meta.resolve('./a.js') + 1", "import.meta.resolve('./a.js')"),
        argumentSet("a resolver taken as a value", "[import.meta.resolve]", "import.meta.resolve"));
  }

  @ParameterizedTest
  @MethodSource("positions")
  @DisplayName("a reference spans exactly the text a rewrite or a message needs")
  void locatesReferences(String source, String expected) {
    assertThat(ModuleReferences.of(source))
        .singleElement()
        .satisfies(reference ->
            assertThat(source.substring(reference.start(), reference.end())).isEqualTo(expected));
  }

  /// Statements that parse the same in any order, with the references of each.
  private static final List<Map.Entry<String, List<String>>> STATEMENTS =
      List.of(
          Map.entry("import a from './a.js';", List.of("IMPORT ./a.js")),
          Map.entry("export { b } from \"./b.js\";", List.of("IMPORT ./b.js")),
          Map.entry("export { c, d as from };", List.of()),
          Map.entry("await import('./e.js');", List.of("DYNAMIC ./e.js")),
          Map.entry("f(new URL('./g.bin', import.meta.url));", List.of("FILE ./g.bin")),
          Map.entry(
              "h = `it's ${import('./h.js')} // ${{ a: '}' }.a} \\` /*`;",
              List.of("DYNAMIC ./h.js")),
          Map.entry("i = a / b / c;", List.of()),
          Map.entry("i /= 2; i++ / 2; --i / 2;", List.of()),
          Map.entry("j = [1 / 2, /[\"'`/]\\/*/g, .5 / 1e3];", List.of()),
          Map.entry("if (k) /'/.test(k); else /\"/.exec(k);", List.of()),
          Map.entry("while (k(1)) { l() } /'/g.exec(k);", List.of()),
          Map.entry("m = { if: 1 } / 2; m.return / 2; m.if(1) / 2;", List.of()),
          Map.entry("n = (a) => { return /'/ }; n = typeof /'/;", List.of()),
          Map.entry("// it's import('./no.js')", List.of()),
          Map.entry("/* ' ` \" */", List.of()),
          Map.entry("o = 'a\\\\'; o = \"it's \\\"\";", List.of()),
          Map.entry("p.import('./no.js'); p?.import(q);", List.of()));

  @Test
  @DisplayName("no statement changes how the next ones are read")
  void readsStatementsInAnyOrder() {
    for (var seed = 0; seed < 3_000; seed++) {
      var random = new SplittableRandom(seed);
      var source = new StringBuilder();
      var expected = new ArrayList<String>();
      for (var count = 0; count < 8; count++) {
        var statement = STATEMENTS.get(random.nextInt(STATEMENTS.size()));
        source.append(statement.getKey()).append('\n');
        expected.addAll(statement.getValue());
      }
      assertThat(ModuleReferences.of(source.toString()))
          .as(source.toString())
          .extracting(reference -> reference.kind() + " " + reference.specifier())
          .isEqualTo(expected);
    }
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "import",
        "import(",
        "import.",
        "import.meta",
        "import.meta.",
        "import a from",
        "export *",
        "export {",
        "new URL(",
        "'./a.js",
        "`./a.js",
        "`${",
        "`${import('./a.js')",
        "/re",
        "/[",
        "/* ",
        "'\\",
        "`\\",
        "/\\",
        ")",
        "}",
        "import.meta[",
        "import.meta.url,)"
      })
  @DisplayName("source cut short at any point is read without failing")
  void readsTruncatedSource(String source) {
    assertThatCode(() -> ModuleReferences.of(source)).doesNotThrowAnyException();
  }
}
