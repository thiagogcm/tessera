package dev.nthings.site.ecosystem;

/// Who takes part in a run.
public enum Participant {
  CUSTOMER("Customer"),
  BUDGET("Budget app"),
  LOANS("Loans app"),
  SERVER("Server"),
  BANK("Bank"),
  DIRECTORY("Directory");

  public final String title;

  Participant(String title) {
    this.title = title;
  }
}
