package example;

import module dev.nthings.tessera.compiler;

import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.*;

public class Tabs {
  public static void main(String[] args) {
    var tabs =
        ContentTabs.of("Format")
            .scopeStyles(s ->
                s.part(ContentTabs.SELECTED_TAB, tab -> tab.fontWeight(700))
                    .part(
                        ContentTabs.ICON.whenParent(State.SELECTED),
                        icon -> icon.fontSize(px(20)))
                    .part(
                        ContentTabs.TAB,
                        tab ->
                            tab.on(
                                State.FOCUS_VISIBLE,
                                focus ->
                                    focus
                                        .focusRing(Tokens.TEXT_PRIMARY)
                                        .outlineOffset(px(-3)))))
            .tab("source", "Source", p("Java source"))
            .tab("output", "Output", span("→"), p("Rendered HTML"));

    var page = PageDocument.of("Formats", Elements.main(h1("Formats"), tabs));
    var result = Compiler.forPage().compile(page);
    assert result.css().contains("font-size:20px");
    assert result.css().contains("outline-offset:-3px");
    assert result.html().contains("role=\"tablist\"");
    assert result.css().replace(" ", "").contains("font-weight:700");
  }
}
