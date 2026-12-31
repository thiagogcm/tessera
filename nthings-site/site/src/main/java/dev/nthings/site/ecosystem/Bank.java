package dev.nthings.site.ecosystem;

import static dev.nthings.site.ecosystem.Participant.BANK;
import static dev.nthings.site.ecosystem.Participant.SERVER;

import module java.base;

/// The holder of the accounts. It knows about a token only what the [Server] tells.
final class Bank {
  private final Server server;
  private final Evidence evidence;

  Bank(Server server, Evidence evidence) {
    this.server = server;
    this.evidence = evidence;
  }

  /// The accounts that `app` can read with `token`.
  Answer<Set<String>> read(Participant app, String token) {
    var status =
        evidence
            .call(
                BANK,
                SERVER,
                "What is this token for?",
                () -> Answer.given(server.status(token)),
                Bank::words)
            .answer()
            .value();
    if (!status.active() || status.app() != null && status.app() != app) {
      return Answer.refused("invalid_token");
    }
    return Answer.given(status.accounts());
  }

  private static String words(Server.Status status) {
    if (!status.active()) {
      return "Not active";
    }
    return "Active, for "
        + Rehearsal.list(status.accounts())
        + (status.app() == null ? "" : ", held by the " + status.app().title);
  }
}
