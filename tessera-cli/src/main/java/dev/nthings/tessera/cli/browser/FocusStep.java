package dev.nthings.tessera.cli.browser;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import dev.nthings.tessera.cli.protocol.Packaged;
import org.jspecify.annotations.Nullable;

/// The initial focus has no key. A null focus means no page control held focus at this step.
record FocusStep(
    @Nullable String key,
    String url,
    @Nullable Control focus,
    @Nullable AccessibilityReport accessibility) {
  record Control(
      String element,
      boolean focusVisible,
      boolean inModal,
      @Nullable String valueText,
      @Nullable String activeDescendant,
      @Nullable Boolean expanded) {}

  static FocusStep read(Page page, @Nullable String key) {
    // Let handlers reconcile their children and any after-render focus request before sampling.
    var url =
        (String)
            page.evaluate(
                """
                () => new Promise(done => requestAnimationFrame(() => requestAnimationFrame(
                  () => done(location.pathname + location.search + location.hash))))
                """);
    var active = page.locator("css=:focus");
    var control =
        (String)
            active.evaluateAll(
                """
                active => {
                  const el = active.at(-1);
                  return el ? JSON.stringify({
                    element: el.localName + (el.id ? '#' + el.id : ''),
                    focusVisible: el.matches(':focus-visible'),
                    inModal: !!el.closest('dialog:modal'),
                    valueText: el.getAttribute('aria-valuetext'),
                    activeDescendant: el.getAttribute('aria-activedescendant'),
                    expanded: el.matches('details > summary') ? el.parentElement.open : null
                  }) : null;
                }
                """);
    if (control == null) {
      return new FocusStep(key, url, null, null);
    }
    return new FocusStep(
        key,
        url,
        Packaged.JSON.fromJson(control, Control.class),
        // A scrollable region can contain thousands of rows. Leave its full tree to
        // --accessibility.
        AccessibilityReport.read(active.last(), new Locator.AriaSnapshotJSONOptions().setDepth(1)));
  }

  String toText() {
    var name = key == null ? "Start" : key;
    if (focus == null || accessibility == null) {
      return name + " → no focused control\n";
    }
    var out = new StringBuilder(name).append(" → ").append(focus.element());
    if (focus.focusVisible()) {
      out.append(" :focus-visible");
    }
    if (focus.inModal()) {
      out.append(" in modal");
    }
    var expanded = focus.expanded();
    if (expanded != null) {
      out.append(expanded ? " expanded" : " collapsed");
    }
    if (focus.activeDescendant() != null) {
      out.append(" active descendant #").append(focus.activeDescendant());
    }
    if (focus.valueText() != null) {
      out.append(' ').append(focus.valueText());
    }
    return out.append('\n').append(accessibility.toText()).toString();
  }
}
