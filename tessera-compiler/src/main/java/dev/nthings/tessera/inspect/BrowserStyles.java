package dev.nthings.tessera.inspect;

import dev.nthings.tessera.document.PageScript;

/// Opt-in CSS diagnostics for a disposable browser page. No browser dependency is needed to compile
/// or publish a site.
public final class BrowserStyles {
  private BrowserStyles() {}

  /// A JavaScript function for Playwright's `locator.evaluate(BrowserStyles.script(), "color")`.
  /// Pass a CSS longhand name or custom property. The result holds the computed value, warnings and
  /// a list of nodes from the target up to the root. Each node's matches are in descending author
  /// cascade order for that element. Ancestors are reported independently of inheritance.
  ///
  /// This temporarily adds private custom properties to readable author rules. Use on a test page
  /// with a light DOM. See the diagnostics guide for limitations.
  public static String script() {
    return PageScript.fromResource("browser-styles", BrowserStyles.class, "browser-styles.js")
        .module()
        .replace("/* read Java source */", BrowserSource.script());
  }
}
