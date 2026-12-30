package example;

import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.*;

import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.compiler.SiteProject;
import dev.nthings.tessera.document.DocumentElement;
import dev.nthings.tessera.document.Documents;
import dev.nthings.tessera.document.GraalWebImage;
import dev.nthings.tessera.document.WasmActivation;
import dev.nthings.tessera.page.PageDocument;
import dev.nthings.tessera.site.SiteDefinition;
import dev.nthings.tessera.site.SiteRoute;
import java.nio.file.Path;

public final class Site implements SiteProject {
  @Override
  public SiteDefinition definition() {
    var folder = Boolean.getBoolean("tessera.sources") ? "target/inspection" : "target";
    var entry = GraalWebImage.read(Path.of(folder, "checkout.twi"))
        .withDependency("readings", Asset.file(Checkout.DATA, Path.of("readings.txt")));
    var sample = new Checkout().fallback(Documents.wasmStart("Load latest readings")
        .id(Checkout.REFRESH));
    var shell = main(h1("Checkout latency"), p("One reading per minute, in milliseconds."))
        .maxInlineSize(rem(46)).mx(auto()).px(rem(1)).py(rem(2));
    var content = DocumentElement.of(shell).child(Documents.wasmMount(
        "checkout", "latency", entry, WasmActivation.PRESS, sample));
    return SiteDefinition.of(SiteRoute.of("/", PageDocument.of("Checkout latency", content)));
  }
}
