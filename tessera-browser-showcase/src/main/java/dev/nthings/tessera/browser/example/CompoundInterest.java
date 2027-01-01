package dev.nthings.tessera.browser.example;

import dev.nthings.tessera.browser.NumericWorkers;

/// Compute one annual rate scenario, keeping the successive year-end balances in double precision.
public final class CompoundInterest {
  private CompoundInterest() {}

  public static void main(String[] args) {
    NumericWorkers.serve(job -> {
      var rate = job.input().column("rates").get(job.index());
      var amount = job.input().value("principal");
      var balances = job.output().doubles("balances").reserve(job.steps());
      for (int year = 0; year < job.steps(); year++) {
        amount *= 1 + rate;
        balances.add(amount);
      }
    });
  }
}
