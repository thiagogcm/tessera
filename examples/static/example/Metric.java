package example;

import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.core.Elements.span;
import static dev.nthings.tessera.core.Elements.strong;

import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.components.ComponentPart;
import dev.nthings.tessera.components.ComponentStyle;
import dev.nthings.tessera.components.ScopedComponent;
import dev.nthings.tessera.components.Size;
import dev.nthings.tessera.components.StyleRecipe;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.core.ViewContext;
import dev.nthings.tessera.css.Tokens;
import dev.nthings.tessera.page.PageDocument;

public final class Metric extends ScopedComponent<Metric> {
  public static final ComponentPart<Metric> VALUE = ComponentPart.of(Metric.class, ":scope > strong");

  private final String label;
  private final String value;

  public Metric(String label, String value) {
    this.label = label;
    this.value = value;
  }

  @Override
  public Metric self() {
    return this;
  }

  @Override
  protected TagElement buildHost(ViewContext context) {
    return div(span(label), strong(value));
  }

  @Override
  protected void defaultStyles(ComponentStyle<Metric> styles) {
    styles.root(s -> s.flex().gap(Tokens.SPACE_2)).part(VALUE, v -> v.fontWeight(500));
  }

  enum Look { NORMAL, EMPHASIS }

  public static void main(String[] args) {
    var metrics =
        StyleRecipe.component(Metric.class, Look.NORMAL, Size.MD, s -> s.root(r -> r.itemsCenter()))
            .variant(Look.EMPHASIS, VALUE.styles(v -> v.fontWeight(700)))
            .size(Size.SM, s -> s.root(r -> r.gap(Tokens.SPACE_1)));
    var sidebar = metrics.withDefaults(Look.EMPHASIS, Size.SM);
    var visits = new Metric("Visits", "480").scopeId("visits").scopeStyles(sidebar.defaults());
    var sales =
        new Metric("Sales", "32")
            .scopeStyles(sidebar.defaults())
            .scopeStyles(VALUE.styles(v -> v.fontWeight(800)));
    var page = PageDocument.of("Today", Elements.main(visits, sales));
    var result = Compiler.forPage().compile(page);
    assert result.html().contains("data-scope-id=\"visits\"");
    assert result.css().contains("font-weight:700");
    assert result.css().contains("font-weight:800");
  }
}
