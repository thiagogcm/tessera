package dev.nthings.site.ecosystem;

/// What is wrong in the [Server] of a run. Each defect is in what the server tells or asks the
/// others, so the server on its own looks right.
public enum Defect {
  NONE("Nothing", "The server does what the specifications ask."),
  WIDER_GRANT(
      "A wider grant",
      "The server tells the bank what the app asked for, not what the customer granted."),
  LOOSE_TOKEN(
      "A loose token",
      "The server issues a token to one app, and does not tell the bank which app that is."),
  LATE_WITHDRAWAL(
      "A late withdrawal",
      "The server closes a consent that the customer withdraws, and still tells the bank that its"
          + " token is active."),
  OLD_DIRECTORY(
      "An old directory",
      "The server reads the participants once, when it starts, and never asks the directory"
          + " again.");

  /// Its name, and what the server does because of it.
  public final String title;

  public final String description;

  Defect(String title, String description) {
    this.title = title;
    this.description = description;
  }
}
