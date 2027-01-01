package dev.nthings.tessera.internal.portable;

import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.core.Elements.fragment;
import static dev.nthings.tessera.core.Elements.li;
import static dev.nthings.tessera.core.Elements.main;
import static dev.nthings.tessera.core.Elements.p;
import static dev.nthings.tessera.core.Elements.ul;
import static dev.nthings.tessera.internal.portable.LinkedDom.dom;
import static dev.nthings.tessera.internal.portable.LinkedDom.page;
import static dev.nthings.tessera.internal.portable.LinkedDom.semantics;
import static dev.nthings.tessera.support.Snapshots.render;
import static dev.nthings.tessera.support.Snapshots.styleRules;
import static org.assertj.core.api.Assertions.assertThat;

import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.components.Button;
import dev.nthings.tessera.components.Callout;
import dev.nthings.tessera.components.CodeBlock;
import dev.nthings.tessera.components.Field;
import dev.nthings.tessera.components.Forms;
import dev.nthings.tessera.components.Heading;
import dev.nthings.tessera.components.Image;
import dev.nthings.tessera.components.ImageSources;
import dev.nthings.tessera.core.BuiltinCommand;
import dev.nthings.tessera.core.Content;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.HtmlTag;
import dev.nthings.tessera.core.InputType;
import dev.nthings.tessera.core.OutlineHeading;
import dev.nthings.tessera.core.Role;
import dev.nthings.tessera.core.Scope;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.core.TagName;
import dev.nthings.tessera.core.ViewContext;
import dev.nthings.tessera.css.Animatable;
import dev.nthings.tessera.css.ColorScheme;
import dev.nthings.tessera.css.Container;
import dev.nthings.tessera.css.CssImage;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.DesignToken;
import dev.nthings.tessera.css.ScopeStyle;
import dev.nthings.tessera.css.Spring;
import dev.nthings.tessera.css.State;
import dev.nthings.tessera.css.Theme;
import dev.nthings.tessera.css.Transition;
import dev.nthings.tessera.document.DocumentComponent;
import dev.nthings.tessera.document.DocumentContext;
import dev.nthings.tessera.internal.css.StyleSheet;
import dev.nthings.tessera.internal.engine.LinkedNode;
import dev.nthings.tessera.page.PageDocument;
import dev.nthings.tessera.support.Diagnostics;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

@DisplayName("Document and portable tree parity")
class DocumentParityTest {

  @Test
  @DisplayName(
      "the document and portable tree render the same semantics and the same component and utility"
          + " rules")
  void expansionPreservesSemanticsAndStyles() {
    var content =
        main()
            .children(
                Button.of("Save"),
                CodeBlock.of("a\n\n \nb\n").plain(),
                Field.of("Name", Forms.input("name", InputType.TEXT)).hint("Full name"),
                fragment().children(p().text("Visible"), p().text("Details")),
                Image.of("https://example.com/photo.png", "External")
                    .unknownDimensions()
                    .sources(
                        ImageSources.densities(
                            new ImageSources.Density("https://example.com/photo@2x.png", 2))),
                ul().role(Role.LIST)
                    .child(fragment().child(li().role(Role.LISTITEM).text("Entry"))));
    var live = render(content);
    var page = Compiler.forPage().compile(PageDocument.of("Editor", content));

    assertThat(semantics(dom(live))).isEqualTo(semantics(Jsoup.parse(page.html())));
    assertThat(styleRules(live))
        .filteredOn(
            rule -> rule.startsWith("@layer utilities{") || rule.startsWith("@layer components{"))
        .isNotEmpty()
        .allSatisfy(rule ->
            assertThat(page.css())
                .contains(rule.substring(rule.indexOf('{') + 1, rule.length() - 1)));
  }

  @Test
  @DisplayName(
      "the document and portable tree compile spring, state, container and scope rules"
          + " byte-identically")
  void conditionalRulesMatchAcrossBackends() {
    var wide = Container.unnamed(Container.Type.INLINE_SIZE).atLeast(CssLength.rem(30));
    var content =
        main()
            .children(
                div()
                    .transition(Transition.spring(Spring.BOUNCY, Animatable.TRANSLATE))
                    .on(State.HOVER, s -> s.opacity(0.9))
                    .on(wide, s -> s.flexRow())
                    .text("Spring"),
                new Springy());
    var live = styleRules(render(content));
    var page = Compiler.forPage().compile(PageDocument.of("Springs", content));

    assertThat(live)
        .filteredOn(
            rule -> rule.startsWith("@layer utilities{") || rule.startsWith("@layer components{"))
        .hasSize(2)
        .allSatisfy(rule ->
            assertThat(page.css())
                .contains(rule.substring(rule.indexOf('{') + 1, rule.length() - 1)));
    assertThat(String.join("", live)).contains(Spring.BOUNCY.easing().toCss());
  }

  static Stream<Arguments> invalidContent() {
    var command = ElementRef.scoped("target");
    var label = ElementRef.scoped("label-target");
    return Stream.of(
        Arguments.of(
            main().child(Elements.el(HtmlTag.IMG).attr("src", "/image.png")),
            List.of("image-alt", "image-dimensions")),
        Arguments.of(
            main()
                .children(
                    Elements.button().text("Open").command(command, BuiltinCommand.SHOW_MODAL),
                    fragment().child(div().id(command))),
            List.of("incompatible-command-target")),
        Arguments.of(
            main()
                .children(
                    Elements.label().labelFor(label).text("Name"),
                    fragment().child(div().id(label))),
            List.of("label-target")));
  }

  @ParameterizedTest
  @MethodSource("invalidContent")
  @DisplayName("the document and portable tree reject the same element and reference errors")
  void bothBackendsRejectTheSameErrors(Content content, List<String> rules) {
    assertThat(Diagnostics.rules(() -> render(content))).containsExactlyInAnyOrderElementsOf(rules);
    assertThat(Diagnostics.rules(() -> page(content))).containsExactlyInAnyOrderElementsOf(rules);
  }

  @Test
  @DisplayName("mounted rules apply beneath the mount host and never restyle the host page")
  void embeddedRulesStayUnderTheMountHost() {
    var theme = Theme.defaults();
    var rules = styleRules(render(main().child(Button.of("Save"))));
    var base = StyleSheet.embeddedBaseRules(theme);

    assertThat(rules)
        .isNotEmpty()
        .noneMatch(rule -> rule.startsWith("@layer reset{") || rule.startsWith("@layer theme{"));
    var hosts =
        List.of(
            "[" + StyleSheet.ROOT_ATTRIBUTE + "]",
            "[" + StyleSheet.THEME_ATTRIBUTE + "=\"" + StyleSheet.themeKey(theme) + "\"]");
    assertThat(base.stream().flatMap(rule -> selectors(rule).stream()))
        .isNotEmpty()
        .allSatisfy(selector -> assertThat(hosts).anyMatch(selector::startsWith));
    assertThat(String.join("", base)).doesNotContain(":root", "@view-transition");
  }

  @Test
  @DisplayName(
      "an outline heading renders alike in the document and portable tree and feeds the document"
          + " outline")
  void outlineHeadingFeedsTheDocumentOutline() {
    var target = ElementRef.page("intro");
    var heading = Heading.of(2, "Intro").id(target).outline(target);
    var live = dom(render(main().child(heading)));
    var page = page(main().child(heading).child(new OutlineEcho()));

    for (var document : List.of(live, page)) {
      assertThat(document.select("h2").text()).isEqualTo("Intro");
      assertThat(document.select("h2").attr("id")).isEqualTo("intro");
    }
    assertThat(page.select("p").text()).isEqualTo("Intro");
  }

  @Test
  @DisplayName("an unbound outline fails static linking and renders in the portable tree")
  void unboundOutlineFailsStaticLinking() {
    var content = main().child(Heading.of(2, "Missing").outline(ElementRef.page("missing")));

    assertThat(Diagnostics.rules(() -> page(content))).containsExactly("unbound-reference");
    var live = dom(render(content));
    assertThat(live.select("h2").text()).isEqualTo("Missing");
    assertThat(live.select("h2").hasAttr("id")).isFalse();
  }

  @Test
  @DisplayName("bundled icons render as SVG elements in the document and portable tree")
  void bundledIconsRenderAsSvg() {
    var content = main().child(Callout.of(Callout.Kind.NOTE, "Read this"));
    var page = page(content);
    var snapshot = render(content);

    assertThat(page.select("aside svg > *")).isNotEmpty();
    var svg =
        snapshot.roots().stream()
            .flatMap(LinkedNode::tags)
            .filter(tag -> tag.tag().tagName().equals("svg"))
            .findFirst()
            .orElseThrow();
    assertThat(svg.tags())
        .allSatisfy(tag -> assertThat(tag.tag().namespace()).isEqualTo(TagName.Namespace.SVG));
    assertThat(semantics(dom(snapshot))).isEqualTo(semantics(page));
  }

  @Test
  @DisplayName("a scope host and a nested scope keep their own markers, with no wrapper added")
  void scopesKeepTheirOwnMarkers() {
    var content =
        main().children(new ItemList(), new Weighted("outer", 600, div().child(new Inner())));

    for (var document : List.of(dom(render(content)), page(content))) {
      var list = document.selectFirst("main > ul[data-scope-id=items]");
      var outer = document.selectFirst("main > div[data-scope-id=outer]");
      var inner = document.selectFirst("main > div > p[data-scope-id=outer--inner]");
      assertThat(list).isNotNull();
      assertThat(list.children().eachText()).containsExactly("One", "Two");
      assertThat(outer).isNotNull();
      assertThat(inner).isNotNull();
      assertThat(outer.attr("data-scope")).isNotEqualTo(inner.attr("data-scope"));
    }
  }

  @Test
  @DisplayName(
      "live declarations compile to plain values in static output and custom properties live")
  void liveDeclarationsCompileDifferentlyPerBackend() {
    var box = div().live(style -> style.inlineSize(CssLength.px(7)));
    var staticCss = Compiler.forPage().compile(PageDocument.of("Live", main(box))).css();
    var liveTag = (LinkedNode.Tag<?>) render(box).roots().getFirst();

    assertThat(staticCss).contains("inline-size:7px").doesNotContain("--tl-");
    assertThat(liveTag.liveProperties()).containsEntry("--tl-inline-size", "7px");
  }

  /// The selectors of the rules in `css`, looking through at-rules.
  private static List<String> selectors(String css) {
    var found = new ArrayList<String>();
    var depth = 0;
    var prelude = new StringBuilder();
    var openAtRules = new ArrayList<Integer>();
    for (var c : css.toCharArray()) {
      if (c == '{') {
        var text = prelude.toString().strip();
        if (text.startsWith("@")) {
          openAtRules.add(depth);
        } else if (openAtRules.contains(depth - 1) || depth == 0) {
          for (var selector : text.split(",(?![^()]*\\))")) {
            found.add(selector.strip());
          }
        }
        depth++;
        prelude.setLength(0);
      } else if (c == '}') {
        depth--;
        openAtRules.remove(Integer.valueOf(depth));
        prelude.setLength(0);
      } else if (c == ';') {
        prelude.setLength(0);
      } else {
        prelude.append(c);
      }
    }
    return found;
  }

  /// Renders the titles collected before this component expands.
  private static final class OutlineEcho implements DocumentComponent {
    @Override
    public Content expand(DocumentContext context) {
      var titles = context.headings().stream().map(OutlineHeading::title).toList();
      return p().text(String.join(",", titles));
    }
  }

  private record Springy() implements Scope {
    @Override
    public void configureScope(ScopeStyle scope) {
      scope.root(style ->
          style.transition(Transition.spring(Spring.SNAPPY, Animatable.TRANSFORM)).opacity(1));
    }

    @Override
    public TagElement expand(ViewContext context) {
      return p().text("Springy");
    }
  }

  private record ItemList() implements Scope {
    @Override
    public String scopeId() {
      return "items";
    }

    @Override
    public TagElement expand(ViewContext context) {
      return ul().children(li().text("One"), li().text("Two"));
    }
  }

  private record Weighted(String scopeId, int weight, TagElement content) implements Scope {
    @Override
    public String scopeName() {
      return "weighted-" + scopeId;
    }

    @Override
    public void configureScope(ScopeStyle scope) {
      scope.root(style -> style.fontWeight(weight));
    }

    @Override
    public TagElement expand(ViewContext context) {
      return content;
    }
  }

  private record Inner() implements Scope {
    @Override
    public String scopeId() {
      return "inner";
    }

    @Override
    public String scopeName() {
      return "inner";
    }

    @Override
    public void configureScope(ScopeStyle scope) {
      scope.root(style -> style.fontWeight(700));
    }

    @Override
    public TagElement expand(ViewContext context) {
      return p().text("Inside");
    }
  }

  @Test
  void liveThemeKeepsBothBranchesWithoutAnInlineOverride() {
    var art = new DesignToken.Image("art", CssImage.none());
    var theme =
        Theme.defaults().with(art, CssImage.lightDark(CssImage.none(), CssImage.url("/night.jpg")));
    var tree = render(div().live(style -> style.theme(theme)));
    var tag = (LinkedNode.Tag<?>) tree.roots().getFirst();
    assertThat(tag.liveProperties())
        .doesNotContainKey("--art")
        .containsEntry("--tl-light--art", "none")
        .containsKey("--tl-dark--art");
    assertThat(String.join("", styleRules(tree)))
        .contains("--art:var(--tl-light--art)", "--art:var(--tl-dark--art)");
    assertThat(StyleSheet.themeKey(theme))
        .isNotEqualTo(StyleSheet.themeKey(theme.with(art, CssImage.none())));
  }

  @Test
  void colorSchemeBelongsToEachMount() {
    var light = Theme.defaults().withColorScheme(ColorScheme.LIGHT);
    var dark = Theme.defaults().withColorScheme(ColorScheme.DARK);
    assertThat(StyleSheet.themeKey(light)).isNotEqualTo(StyleSheet.themeKey(dark));
    for (var theme : List.of(light, dark)) {
      var css = String.join("", StyleSheet.embeddedBaseRules(theme));
      var selector = "[" + StyleSheet.THEME_ATTRIBUTE + "=\"" + StyleSheet.themeKey(theme) + "\"]";
      assertThat(css).contains(selector + "{color-scheme:" + theme.colorScheme().toCss());
    }
  }
}
