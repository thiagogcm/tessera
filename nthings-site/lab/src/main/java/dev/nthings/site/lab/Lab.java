package dev.nthings.site.lab;

import dev.nthings.site.design.Look;
import dev.nthings.tessera.wasm.BrowserEntry;
import dev.nthings.tessera.wasm.BrowserRoot;
import java.util.Map;

/// The entry point of the browser image: every view the site can mount.
public final class Lab {
  private Lab() {}

  public static void main(String[] args) {
    BrowserEntry.start(
        args,
        Map.of(
            "adf", host -> BrowserRoot.mount(host, new AdfBench(true)::view, Look.theme()),
            "adf-sample",
                host -> BrowserRoot.mount(host, new AdfBench(false)::view, Look.theme())));
  }
}
