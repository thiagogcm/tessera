package dev.nthings.site.ecosystem;

import static dev.nthings.site.ecosystem.Participant.DIRECTORY;
import static dev.nthings.site.ecosystem.Participant.SERVER;

import java.util.EnumSet;
import java.util.Set;

/// The official list of the apps that may take part.
final class Directory {
  private final Evidence evidence;
  private final Set<Participant> apps = EnumSet.of(Participant.BUDGET, Participant.LOANS);

  Directory(Evidence evidence) {
    this.evidence = evidence;
  }

  boolean has(Participant app) {
    return evidence
        .call(
            SERVER,
            DIRECTORY,
            "Is the " + app.title + " a participant?",
            () -> Answer.given(apps.contains(app)),
            found -> found ? "Yes" : "No")
        .answer()
        .value();
  }

  Set<Participant> all() {
    return evidence
        .call(
            SERVER,
            DIRECTORY,
            "Who are the participants?",
            () -> Answer.given(Set.copyOf(apps)),
            found -> found.size() + " apps")
        .answer()
        .value();
  }

  void remove(Participant app) {
    apps.remove(app);
  }
}
