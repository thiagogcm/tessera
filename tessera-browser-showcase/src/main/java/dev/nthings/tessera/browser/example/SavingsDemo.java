package dev.nthings.tessera.browser.example;

import static dev.nthings.tessera.core.Elements.button;
import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.core.Elements.p;

import dev.nthings.tessera.browser.BrowserRoot;
import dev.nthings.tessera.browser.Live;
import dev.nthings.tessera.browser.NumericFrame;
import dev.nthings.tessera.browser.NumericWorkers;
import dev.nthings.tessera.core.Content;
import dev.nthings.tessera.core.Role;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

final class SavingsDemo {
  private @Nullable NumericWorkers workers;
  private int years = 1;
  private String summary = "Calculating…";
  private boolean failed;

  static BrowserRoot mount(String host) {
    var example = new SavingsDemo();
    return BrowserRoot.mount(host, context -> example.view(context.root()));
  }

  private Content view(BrowserRoot root) {
    var another =
        button("Add one year")
            .onClick(() -> {
              years++;
              calculate(root);
            });
    if (workers == null || !workers.available() || failed) {
      another.attr("disabled", "");
    }
    return div(
        p("Compare a $1,000 deposit at 2% and 5% annual interest."),
        p(summary).role(Role.STATUS),
        another,
        Live.effect(
            "rates",
            owner -> {
              workers =
                  owner.numericWorkers(
                      "rates",
                      2,
                      failure -> {
                        failed = true;
                        summary = "Calculation unavailable (" + failure.stage() + ")";
                      });
              calculate(root);
            }));
  }

  private void calculate(BrowserRoot root) {
    summary = "Calculating…";
    var terms = new NumericFrame().put("principal", 1000);
    terms.doubles("rates").add(.02).add(.05);
    Objects.requireNonNull(workers)
        .submit(
            years,
            terms,
            results -> {
              summary =
                  "Year "
                      + years
                      + " · "
                      + amount(results.get(0))
                      + " at 2% · "
                      + amount(results.get(1))
                      + " at 5%";
              root.invalidate();
            });
  }

  private String amount(NumericFrame result) {
    long cents = Math.round(100 * result.column("balances").get(years - 1));
    return "$" + cents / 100 + "." + (cents % 100 < 10 ? "0" : "") + cents % 100;
  }
}
