package dev.nthings.tessera.internal.live;

import static dev.nthings.tessera.core.Elements.a;
import static dev.nthings.tessera.core.Elements.button;
import static dev.nthings.tessera.core.Elements.dialog;
import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.core.Elements.fragment;
import static dev.nthings.tessera.core.Elements.main;
import static dev.nthings.tessera.core.Elements.p;
import static dev.nthings.tessera.core.Elements.span;
import static dev.nthings.tessera.internal.live.LiveDom.page;
import static dev.nthings.tessera.support.Snapshots.render;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.junit.jupiter.params.provider.Arguments.argumentSet;

import dev.nthings.tessera.components.Card;
import dev.nthings.tessera.components.Icon;
import dev.nthings.tessera.core.Component;
import dev.nthings.tessera.core.Content;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.HtmlTag;
import dev.nthings.tessera.core.InputType;
import dev.nthings.tessera.core.MathTag;
import dev.nthings.tessera.core.Role;
import dev.nthings.tessera.core.SvgTag;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.core.ViewContext;
import dev.nthings.tessera.document.Documents;
import dev.nthings.tessera.support.Diagnostics;
import dev.nthings.tessera.support.Diagnostics.Found;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

@DisplayName("Authoring diagnostics in both backends")
class BackendDiagnosticsTest {

  /// The rules and tags each backend reports for `content`.
  private static void assertBothReport(Content content, String rule, String tag) {
    assertThat(Diagnostics.of(() -> page(content)))
        .extracting(Found::rule, Found::tag)
        .containsExactly(tuple(rule, tag));
    assertThat(Diagnostics.of(() -> render(content)))
        .extracting(Found::rule, Found::tag)
        .containsExactly(tuple(rule, tag));
  }

  static Stream<Arguments> unnamedControls() {
    return Stream.of(
        argumentSet(
            "close button showing only an aria-hidden glyph",
            button().child(span().ariaHidden(true).text("×")),
            "button"),
        argumentSet(
            "link whose only text is hidden",
            a("/next").child(span().boolAttr("hidden").text("Next")),
            "a"),
        argumentSet(
            "button whose text sits under an aria-hidden wrapper",
            button().child(span().ariaHidden(true).child(span().text("Save"))),
            "button"),
        argumentSet(
            "icon button declared inside a dialog",
            dialog().ariaLabel("Confirm").child(div().role(Role.BUTTON)),
            "div"));
  }

  @ParameterizedTest
  @MethodSource("unnamedControls")
  @DisplayName("a control without text that assistive technology reads has no name")
  void hiddenTextDoesNotName(TagElement control, String tag) {
    assertBothReport(main().child(control), "role-name-required", tag);
  }

  @Test
  @DisplayName("hidden decoration beside visible text or an aria-label still names a control")
  void visibleTextOrLabelNames() {
    var content =
        main()
            .children(
                button().ariaLabel("Close").child(span().ariaHidden(true).text("×")),
                button().children(span().ariaHidden(true).text("+"), span().text("Add")),
                a("/next").children(span().text("Next"), span().ariaHidden(true).text("→")));

    page(content);
    render(content);
  }

  @Test
  @DisplayName("a descendant named by aria-labelledby names its control")
  void labelledDescendantNames() {
    var caption = ElementRef.scoped("caption");
    var content =
        main()
            .children(
                p().id(caption).text("Search"),
                button().child(span().role(Role.IMG).ariaLabelledBy(caption)));

    page(content);
    render(content);
  }

  @Test
  @DisplayName("a picture is checked through fragments and keys")
  void pictureRatioLooksThroughGroups() {
    var picture =
        Elements.picture()
            .child(
                fragment()
                    .children(
                        Elements.source().attr("srcset", "/wide.png"),
                        Elements.img("/square.png", "Harbor").aspectRatio(1, 1).key("fallback")));

    assertBothReport(main().child(picture), "picture-ratio", "picture");
  }

  static Stream<Arguments> rewrittenNesting() {
    return Stream.of(
        argumentSet(
            "a block in a paragraph, through an inline element", p(span().child(div())), "div"),
        argumentSet("Markdown-like paragraphs in a paragraph", p(p("Read the guide.")), "p"),
        argumentSet(
            "a form in a form",
            Elements.form().child(div().child(Elements.form().ariaLabel("Search"))),
            "form"),
        argumentSet(
            "a heading in a heading",
            Elements.h2().children(span().text("A"), Elements.h3("B")),
            "h3"),
        argumentSet(
            "a list item without its own list",
            Elements.ul().child(Elements.li().child(div().child(Elements.li("Nested")))),
            "li"),
        argumentSet(
            "a description in a term",
            Elements.dl().child(Elements.dt().child(Elements.dd().text("Meaning"))),
            "dd"),
        argumentSet("a cell outside a row", Elements.table().child(Elements.td().text("1")), "td"),
        argumentSet("a row outside a table", div().child(Elements.tr()), "tr"),
        argumentSet(
            "a block between the rows of a table",
            Elements.table().child(Elements.tbody().child(div().text("Total"))),
            "div"),
        argumentSet("text in a row", Elements.table().child(Elements.tr().text("Total")), "tr"));
  }

  @ParameterizedTest
  @MethodSource("rewrittenNesting")
  @DisplayName("nesting that an HTML parser would rewrite is reported where it breaks")
  void reportsRewrittenNesting(TagElement content, String tag) {
    assertBothReport(main().child(content), "invalid-nesting", tag);
  }

  @Test
  @DisplayName("nesting that an HTML parser keeps is accepted")
  void acceptsKeptNesting() {
    var content =
        main()
            .children(
                p().child(button().child(div().text("Card button"))),
                Elements.ul()
                    .child(
                        Elements.li()
                            .children(p("Outer"), Elements.ul().child(Elements.li("Inner")))),
                Elements.table()
                    .children(
                        Elements.tr()
                            .child(
                                Elements.td()
                                    .children(
                                        p("Cell"),
                                        Elements.table()
                                            .child(Elements.tr().child(Elements.td("1"))))),
                        Elements.tr()
                            .child(
                                Elements.td().child(Elements.form().child(button().text("Send"))))),
                Elements.dl()
                    .child(div().children(Elements.dt("Term"), Elements.dd().child(p("Text")))));

    page(content);
    render(content);
  }

  /// A component that places itself `branches` times without an end.
  record Endless(int branches) implements Component {
    @Override
    public TagElement expand(ViewContext context) {
      var body = div();
      for (var i = 0; i < branches; i++) {
        body.child(new Endless(branches));
      }
      return body;
    }
  }

  @ParameterizedTest
  @ValueSource(ints = {1, 2})
  @DisplayName("content that places itself without an end is reported once, naming the component")
  void reportsEndlessContent(int branches) {
    for (var found :
        List.of(
            Diagnostics.of(() -> page(main().child(new Endless(branches)))),
            Diagnostics.of(() -> render(main().child(new Endless(branches)))))) {
      assertThat(found).extracting(Found::rule).containsExactly("nesting-depth");
      assertThat(found.getFirst().components()).contains("Endless").hasSizeLessThan(10);
    }
  }

  @Test
  @DisplayName("a deep thread of nested comments compiles")
  void acceptsDeepContent() {
    var thread = div().text("Last reply");
    for (var i = 0; i < 400; i++) {
      thread = div().child(thread);
    }
    var content = main().child(thread);

    assertThat(page(content).select("main div")).hasSize(401);
    render(content);
  }

  @Test
  @DisplayName("a label without readable text does not name the control that points to it")
  void emptyLabelsDoNotName() {
    var caption = ElementRef.scoped("caption");
    assertBothReport(
        main().children(span().id(caption), button().ariaLabelledBy(caption)),
        "role-name-required",
        "button");

    var icon = ElementRef.scoped("icon");
    var field = ElementRef.scoped("field");
    var named =
        main()
            .children(
                span().id(icon).ariaLabel("Close"),
                button().ariaLabelledBy(icon),
                Elements.input(InputType.TEXT).id(field).ariaLabel("Amount"),
                Elements.input(InputType.TEXT).ariaLabelledBy(field));
    page(named);
    render(named);
  }

  static Stream<Arguments> unnamedFields() {
    return Stream.of(
        argumentSet("text field", Elements.input(InputType.TEXT), "input"),
        argumentSet("input without a type", Elements.el(HtmlTag.INPUT), "input"),
        argumentSet(
            "text field with only a placeholder",
            Elements.input(InputType.EMAIL).attr("placeholder", "Email"),
            "input"),
        argumentSet("checkbox", Elements.input(InputType.CHECKBOX), "input"),
        argumentSet(
            "push button without a value",
            Elements.el(HtmlTag.INPUT).attr("type", "button"),
            "input"),
        argumentSet(
            "submit button with an empty value",
            Elements.el(HtmlTag.INPUT).attr("type", "submit").attr("value", ""),
            "input"),
        argumentSet(
            "image button without alt",
            Elements.el(HtmlTag.INPUT).attr("type", "image").attr("src", "/go.png"),
            "input"),
        argumentSet("textarea", Elements.textarea(), "textarea"),
        argumentSet("select", Elements.select().child(Elements.option("a", "A")), "select"),
        argumentSet("iframe", Elements.iframe().attr("src", "/embed"), "iframe"));
  }

  @ParameterizedTest
  @MethodSource("unnamedFields")
  @DisplayName("a native field or iframe without a label has no name")
  void nativeFieldsNeedNames(TagElement field, String tag) {
    assertBothReport(main().child(field), "role-name-required", tag);
  }

  @Test
  @DisplayName("labels, titles and browser defaults name native fields and iframes")
  void namedFieldsAreAccepted() {
    var email = ElementRef.scoped("email");
    var content =
        main()
            .children(
                Elements.label().labelFor(email).text("Email"),
                Elements.input(InputType.EMAIL).id(email),
                Elements.label().text("Notes").child(Elements.textarea()),
                Elements.select().ariaLabel("Plan").child(Elements.option("a", "A")),
                Elements.input(InputType.SEARCH).title("Search"),
                Elements.input(InputType.HIDDEN).attr("name", "token"),
                Elements.el(HtmlTag.INPUT).attr("type", "submit"),
                Elements.el(HtmlTag.INPUT).attr("type", "reset"),
                Elements.el(HtmlTag.INPUT).attr("type", "button").attr("value", "Copy"),
                Elements.el(HtmlTag.INPUT)
                    .attr("type", "image")
                    .attr("src", "/go.png")
                    .attr("alt", "Go"),
                Elements.iframe().attr("src", "/embed").title("Map"),
                Elements.iframe().attr("src", "/frame").role(Role.PRESENTATION),
                div().ariaHidden(true).child(Elements.iframe().attr("src", "/pixel")));

    page(content);
    render(content);
  }

  static Stream<Arguments> invalidControlDefaults() {
    return Stream.of(
        argumentSet(
            "value on a file input",
            Elements.el(HtmlTag.INPUT).attr("type", "FILE").initialValue("x"),
            "initial-value",
            "input"),
        argumentSet(
            "checked on a text input",
            Elements.input(InputType.TEXT).initialChecked(false),
            "initial-checked",
            "input"),
        argumentSet(
            "single value on a multiple select",
            Elements.select().boolAttr("multiple").initialValue("x"),
            "initial-value",
            "select"),
        argumentSet(
            "selection on a single select",
            Elements.select().initialSelectedValues("x"),
            "initial-selection",
            "select"),
        argumentSet(
            "value attribute and initial value",
            Elements.input(InputType.TEXT).attr("VALUE", "x").initialValue("x"),
            "initial-control-conflict",
            "input"),
        argumentSet(
            "checked attribute and initial checked",
            Elements.input(InputType.CHECKBOX).initialChecked(false).boolAttr("CHECKED"),
            "initial-control-conflict",
            "input"),
        argumentSet(
            "textarea text and initial value",
            Elements.textarea().child(fragment().text("Old")).initialValue("New"),
            "initial-control-conflict",
            "textarea"),
        argumentSet(
            "selected option and initial value",
            Elements.select()
                .initialValue("x")
                .child(
                    fragment()
                        .child(
                            Elements.optgroup("Group")
                                .child(Elements.option("x", "X").boolAttr("selected").key("x")))),
            "initial-control-conflict",
            "option"));
  }

  @ParameterizedTest
  @MethodSource("invalidControlDefaults")
  @DisplayName("invalid or conflicting control defaults are reported at the authored control")
  void validatesControlDefaults(TagElement control, String rule, String tag) {
    assertBothReport(main().child(control.ariaLabel("Field")), rule, tag);
  }

  @Test
  @DisplayName("a default matches options produced by late callbacks")
  void matchesLateOptions() {
    var select =
        Elements.select()
            .ariaLabel("Color")
            .initialValue("Blue sky")
            .child(
                Documents.late(_ ->
                    fragment()
                        .children(
                            Elements.option("red", "Red"),
                            Elements.optgroup("Group")
                                .child(Elements.option().text("  Blue\t sky  ")),
                            Elements.option("Blue sky", "Duplicate"))));

    assertThat(page(main().child(select)).select("select option[selected]").eachText())
        .containsExactly("Blue sky");
  }

  @Test
  @DisplayName("SVG shapes outside an svg root, and HTML inside one, are rejected")
  void svgNamespaceTransitionsAreValidated() {
    assertBothReport(
        main().child(div().child(Elements.el(SvgTag.CIRCLE))), "svg-namespace", "circle");
    assertBothReport(main().child(Icon.svg(16, 16).child(div())), "svg-namespace", "div");

    var valid = main().child(Icon.svg(16, 16).child(Elements.el(SvgTag.CIRCLE)));
    page(valid);
    render(valid);
  }

  @Test
  @DisplayName("a formula holds MathML, and HTML only in the elements for text")
  void mathNamespaceTransitionsAreValidated() {
    var fraction = Elements.el(MathTag.MFRAC);
    assertBothReport(main().child(p().child(fraction)), "math-namespace", "mfrac");
    assertBothReport(
        main().child(Elements.el(MathTag.MATH).child(span().text("x"))), "math-namespace", "span");
    assertBothReport(
        main().child(Elements.el(MathTag.MATH).child(Icon.svg(16, 16))), "math-namespace", "svg");
    assertBothReport(
        main()
            .child(
                Elements.el(MathTag.MATH)
                    .child(Elements.el(MathTag.MI).child(Elements.el(MathTag.MN).text("2")))),
        "math-namespace",
        "mn");
    assertBothReport(
        main().child(Icon.svg(16, 16).child(Elements.el(MathTag.MATH))), "svg-namespace", "math");

    var valid =
        main()
            .child(
                p().text("Where ")
                    .child(
                        Elements.el(MathTag.MATH)
                            .children(
                                Elements.el(MathTag.MI).text("x"),
                                Elements.el(MathTag.MTEXT).child(a("/units").text("metres")))));
    assertThat(page(valid).select("p > math > mtext > a").text()).isEqualTo("metres");
    render(valid);
  }

  @Test
  @DisplayName("deferred content is checked against the body it moves to, not its SVG parent")
  void deferredContentIsCheckedWhereItMoves() {
    var deferredShape =
        Icon.svg(16, 16).child(Documents.deferred(Elements.el(SvgTag.PATH).attr("d", "M0 0")));
    var deferredHtml = Icon.svg(16, 16).child(Documents.deferred(p().text("Moved to the body")));

    assertThat(Diagnostics.rules(() -> page(deferredShape))).containsExactly("svg-namespace");
    assertThat(page(deferredHtml).select("body > p").text()).isEqualTo("Moved to the body");
  }

  @Test
  @DisplayName("script URLs are rejected whatever their case, spacing or attribute")
  void scriptUrlsAreRejected() {
    for (var url :
        List.of("javascript:alert(1)", "  JavaScript:alert(1)", "java\tscript:void(0)")) {
      var content =
          main()
              .children(
                  a(url).text("Run"),
                  Elements.el(HtmlTag.A).attr("HREF", url).text("Run"),
                  Icon.svg(16, 16).child(Elements.el(SvgTag.USE).attr("HREF", url)));
      assertThat(Diagnostics.rules(() -> page(content)))
          .filteredOn("script-url"::equals)
          .hasSize(3);
      assertThat(Diagnostics.rules(() -> render(content))).contains("script-url");
    }
    var frame =
        main()
            .child(
                Elements.iframe()
                    .attr("title", "Inline")
                    .attr("SRC", "data:text/html,%3Cscript%3Ealert(1)%3C/script%3E"));
    assertThat(Diagnostics.rules(() -> page(frame))).contains("script-url");
    assertThat(Diagnostics.rules(() -> render(frame))).contains("script-url");
    page(main().child(a("/javascript:guide").text("Guide")));
  }

  @Test
  @DisplayName("content only a page can hold is reported in a browser root, inside its component")
  void documentContentIsReportedInARoot() {
    var content = Card.of("Notice").scopeId("notice").body(Documents.rawHtml("<b>Trusted</b>"));

    assertThat(page(main().child(content)).select("b").text()).isEqualTo("Trusted");
    assertThat(Diagnostics.of(() -> render(main().child(content))))
        .extracting(Found::rule, Found::components)
        .containsExactly(tuple("document-only-content", List.of("card[notice]")));
  }
}
