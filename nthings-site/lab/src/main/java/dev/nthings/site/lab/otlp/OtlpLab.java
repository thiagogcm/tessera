package dev.nthings.site.lab.otlp;

import module dev.nthings.tessera.browser;
import module java.base;

import dev.nthings.site.design.Look;

/// The entry point of the browser image with otlp4j.
public final class OtlpLab {
  private OtlpLab() {}

  public static void main(String[] args) {
    BrowserEntry.start(
        args,
        Map.of(
            OtlpBench.VIEW, host -> BrowserRoot.mount(host, new OtlpBench().view(), Look.theme())));
  }
}
