package dev.nthings.site.lab.adf;

import dev.nthings.site.design.Look;
import dev.nthings.tessera.browser.BrowserEntry;
import dev.nthings.tessera.browser.BrowserRoot;
import java.util.Map;

/// The entry point of the browser image with adf4j.
public final class AdfLab {
  private AdfLab() {}

  public static void main(String[] args) {
    BrowserEntry.start(
        args,
        Map.of(
            AdfBench.VIEW, host -> BrowserRoot.mount(host, new AdfBench(true)::view, Look.theme()),
            AdfBench.SAMPLE_VIEW,
                host -> BrowserRoot.mount(host, new AdfBench(false)::view, Look.theme())));
  }
}
