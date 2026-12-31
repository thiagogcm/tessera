package dev.nthings.tessera.internal.resource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.argumentSet;

import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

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
}
