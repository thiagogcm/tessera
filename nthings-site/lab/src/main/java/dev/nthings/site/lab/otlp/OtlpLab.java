package dev.nthings.site.lab.otlp;

import dev.nthings.site.design.Look;
import dev.nthings.tessera.wasm.BrowserEntry;
import dev.nthings.tessera.wasm.BrowserRoot;
import java.util.Map;

/// The entry point of the browser image with otlp4j.
public final class OtlpLab {
  private OtlpLab() {}

  public static void main(String[] args) {
    BrowserEntry.start(
        args,
        Map.of(
            OtlpBench.VIEW, host -> BrowserRoot.mount(host, new OtlpBench()::view, Look.theme())));
  }
}
