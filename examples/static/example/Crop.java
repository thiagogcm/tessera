package example;

import module dev.nthings.tessera.compiler;

import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.*;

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
