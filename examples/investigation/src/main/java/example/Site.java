package example;

import module java.base;
import module dev.nthings.tessera.compiler;

import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.*;

public final class Site implements SiteProject {
  @Override
  public SiteDefinition definition() {
    var folder = Boolean.getBoolean("tessera.sources") ? "target/inspection" : "target";
    var entry = GraalWebImage.read(Path.of(folder, "checkout.twi"))
        .withDependency("readings", Asset.file(Checkout.DATA, Path.of("readings.txt")));
    var shell = main(h1("Checkout latency"), p("One reading per minute, in milliseconds."))
        .maxInlineSize(rem(46)).mx(auto()).px(rem(1)).py(rem(2));
    var content = shell.child(Documents.wasmMount(
        "checkout", "latency", entry, WasmActivation.PRESS, new Checkout().render()));
    return SiteDefinition.of(SiteRoute.of("/", "Checkout latency", content));
  }
}
