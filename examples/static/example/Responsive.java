package example;

import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.css.CssLength.rem;

import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.components.Badge;
import dev.nthings.tessera.components.Button;
import dev.nthings.tessera.components.Size;
import dev.nthings.tessera.components.StyleRecipe;
import dev.nthings.tessera.components.Variant;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.css.Breakpoints;
import dev.nthings.tessera.css.Container;
import dev.nthings.tessera.css.ScopeBlock;
import dev.nthings.tessera.page.PageDocument;

public class Responsive {
  public static void main(String[] args) {
    var panel = Container.named("panel", Container.Type.INLINE_SIZE);
    var sizes = Breakpoints.of(panel, Size.SM).at(rem(36), Size.LG);
    var recipe =
        StyleRecipe.element(Variant.SOLID, Size.SM, s -> s.fontWeight(600))
            .size(Size.SM, s -> s.fontSize(rem(0.75)))
            .size(Size.LG, s -> s.fontSize(rem(1.25)));
    var status = Badge.of("Published").responsive(sizes, recipe::forSize);
    var action = Button.of("Publish").responsive(sizes, recipe::forSize);
    var body = Elements.main(div().container(panel).child(status).child(action));
    ScopeBlock headings = s -> s.select("h2", h -> h.fontWeight(650));
    ScopeBlock links = s -> s.select("a", a -> a.underline());
    var compiler = Compiler.forPage().withDocumentStyles(headings.andThen(links));
    var css = compiler.compile(PageDocument.of("Status", body)).css();
    assert css.contains("h2{font-weight:650}");
    assert css.contains("@container panel (inline-size < 36rem)");
    assert css.contains("font-size:0.75rem");
    assert css.contains("@container panel (inline-size >= 36rem)");
    assert css.contains("font-size:1.25rem");
  }
}
