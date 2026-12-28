package example;

import static dev.nthings.tessera.core.Elements.h1;
import static dev.nthings.tessera.core.Elements.p;

import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.components.ContentTabs;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.State;
import dev.nthings.tessera.css.Tokens;
import dev.nthings.tessera.page.PageDocument;

public class Tabs {
  public static void main(String[] args) {
    var tabs =
        ContentTabs.of("Format")
            .scopeStyles(s ->
                s.part(ContentTabs.SELECTED_TAB, tab -> tab.fontWeight(700))
                    .part(
                        ContentTabs.ICON.whenParent(State.SELECTED),
                        icon -> icon.fontSize(CssLength.px(20)))
                    .part(
                        ContentTabs.TAB,
                        tab ->
                            tab.on(
                                State.FOCUS_VISIBLE,
                                focus ->
                                    focus
                                        .focusRing(Tokens.TEXT_PRIMARY)
                                        .outlineOffset(CssLength.px(-3)))))
            .tab("source", "Source", p("Java source"))
            .tab("output", "Output", Elements.span("→"), p("Rendered HTML"));

    var page = PageDocument.of("Formats", Elements.main(h1("Formats"), tabs));
    var result = Compiler.forPage().compile(page);
    assert result.css().contains("font-size:20px");
    assert result.css().contains("outline-offset:-3px");
    assert result.html().contains("role=\"tablist\"");
    assert result.css().replace(" ", "").contains("font-weight:700");
  }
}
