package example;

import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.core.Elements.h1;
import static dev.nthings.tessera.css.CssLength.px;

import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.components.Image;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.css.Container;
import dev.nthings.tessera.css.ImageFocus;
import dev.nthings.tessera.page.PageDocument;

public class Crop {
  public static void main(String[] args) {
    var frame = Container.named("headland", Container.Type.INLINE_SIZE);
    var lantern = new ImageFocus(1080, 600, 720, 210);
    var photo =
        Image.of("/assets/coast.svg", "Lighthouse at dusk")
            .element(img -> img.id(ElementRef.page("coast")))
            .styles(lantern.crop(1, 1))
            .on(frame.atLeast(px(480)), lantern.crop(3, 1))
            .rounded(px(12));

    var body = Elements.main(h1("Coast"), div(photo).container(frame));
    var result = Compiler.forPage().compile(PageDocument.of("Coast", body));
    assert result.html().contains("id=\"coast\"");
    assert result.css().contains("object-fit:cover");
    assert result.css().contains("@container headland");
    assert result.css().contains("border-radius:12px");
  }
}
