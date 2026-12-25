package dev.nthings.site.lab.adf;

import dev.nthings.site.design.Look;
import dev.nthings.tessera.wasm.BrowserEntry;
import dev.nthings.tessera.wasm.BrowserRoot;
import java.util.Map;

/// The entry point of the browser image with adf4j.
public final class AdfLab {
  private AdfLab() {}

  public static void main(String[] args) {
    BrowserEntry.start(
        args,
        Map.of(
            "adf", host -> BrowserRoot.mount(host, new AdfBench(true)::view, Look.theme()),
            "adf-sample",
                host -> BrowserRoot.mount(host, new AdfBench(false)::view, Look.theme())));
  }
}
