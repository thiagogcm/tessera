package dev.nthings.site.lab.adf;

import module dev.nthings.tessera.browser;
import module java.base;

import dev.nthings.site.design.Look;

/// The entry point of the browser image with adf4j.
public final class AdfLab {
  private AdfLab() {}

  public static void main(String[] args) {
    BrowserEntry.start(
        args,
        Map.of(
            AdfBench.VIEW, host -> BrowserRoot.mount(host, new AdfBench().view(), Look.theme())));
  }
}
