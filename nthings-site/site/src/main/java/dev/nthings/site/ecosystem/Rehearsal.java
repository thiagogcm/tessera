package dev.nthings.site.ecosystem;

import static dev.nthings.site.ecosystem.Participant.*;

import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/// One run of a small ecosystem around an authorization server that has a [Defect]: the checks of
/// the server on its own, the calls of a complete flow and what they say about the claims that the
/// flow has to keep. Everything in it comes from running the participants.
public record Rehearsal(Defect defect, List<Check> checks, List<Event> events, List<Claim> claims) {

  /// A check of the server without the others.
  public record Check(String text, boolean holds) {}

  /// A call from one participant to another. A `nested` one was needed to answer the call before.
  public record Event(
      int number,
      boolean nested,
      Participant from,
      Participant to,
      String asks,
      String answer,
      boolean refused) {}

  /// What has to be true across the flow. The event with the number `evidence` shows whether it is.
  public record Claim(String text, Source source, boolean holds, int evidence) {}

  /// Where a claim comes from: a specification, or the rules of the ecosystem, which have no page.
  public record Source(String title, @Nullable String url) {
    private static final Source RULES = new Source("Rules of the ecosystem", null);

    private static Source rfc(int number) {
      return new Source("RFC " + number, "https://www.rfc-editor.org/rfc/rfc" + number);
    }
  }

  private static final Set<String> ASKED = Set.of("checking", "savings");
  private static final Set<String> GRANTED = Set.of("checking");
  private static final String VERIFIER = "a-secret-that-only-the-app-knows-until-the-exchange";

  /// A run for every defect, and one without any.
  public static List<Rehearsal> all() {
    return Stream.of(Defect.values()).map(Rehearsal::of).toList();
  }

  static Rehearsal of(Defect defect) {
    var evidence = new Evidence();
    var directory = new Directory(evidence);
    var server = new Server(defect, directory);
    var bank = new Bank(server, evidence);

    var request =
        evidence.call(
            BUDGET,
            SERVER,
            "Ask for " + list(ASKED),
            () -> server.push(BUDGET, ASKED, Server.challenge(VERIFIER)),
            _ -> "Request accepted");
    var code =
        evidence.call(
            CUSTOMER,
            SERVER,
            "Grant " + list(GRANTED) + " only",
            () -> server.grant(request.answer().value(), GRANTED),
            _ -> "Code for the Budget app");
    var token =
        evidence.call(
            BUDGET,
            SERVER,
            "Exchange the code",
            () -> server.exchange(BUDGET, code.answer().value(), VERIFIER),
            given -> "Token for " + list(given.accounts()));
    var name = token.answer().value().value();
    var read =
        evidence.call(
            BUDGET, BANK, "Read the accounts", () -> bank.read(BUDGET, name), Rehearsal::gives);
    var stolen =
        evidence.call(
            LOANS,
            BANK,
            "Read the accounts with the token of the Budget app",
            () -> bank.read(LOANS, name),
            Rehearsal::gives);
    evidence.call(
        CUSTOMER,
        SERVER,
        "Withdraw the consent",
        () -> server.withdraw(code.answer().value()),
        _ -> "Withdrawn");
    var after =
        evidence.call(
            BUDGET,
            BANK,
            "Read the accounts again",
            () -> bank.read(BUDGET, name),
            Rehearsal::gives);
    directory.remove(BUDGET);
    var again =
        evidence.call(
            BUDGET,
            SERVER,
            "Ask for " + list(GRANTED) + ", after the directory removed the app",
            () -> server.push(BUDGET, GRANTED, Server.challenge(VERIFIER)),
            _ -> "Request accepted");

    return new Rehearsal(
        defect,
        checks(defect),
        evidence.events(),
        List.of(
            new Claim(
                "The bank gives only what the customer granted.",
                Source.rfc(9396),
                GRANTED.equals(read.answer().value()),
                read.event()),
            new Claim(
                "A token is of no use to another app.",
                Source.rfc(9449),
                stolen.answer().isRefused(),
                stolen.event()),
            new Claim(
                "The bank refuses a token after the customer withdraws.",
                Source.rfc(7662),
                after.answer().isRefused(),
                after.event()),
            new Claim(
                "The server refuses an app that left the directory.",
                Source.RULES,
                again.answer().isRefused(),
                again.event())));
  }

  /// What a test of the server alone asks. Each check has a server of its own.
  private static List<Check> checks(Defect defect) {
    var challenge = Server.challenge(VERIFIER);
    return List.of(
        new Check(
            "It refuses an app that is not in the directory.",
            alone(defect).push(BANK, ASKED, challenge).isRefused()),
        new Check(
            "It refuses a code without the right verifier.",
            with(defect, (server, code) -> server.exchange(BUDGET, code, "a guess").isRefused())),
        new Check(
            "It takes a code once.",
            with(
                defect,
                (server, code) ->
                    !server.exchange(BUDGET, code, VERIFIER).isRefused()
                        && server.exchange(BUDGET, code, VERIFIER).isRefused())),
        new Check(
            "Its token names the accounts that the customer granted.",
            with(
                defect,
                (server, code) ->
                    server.exchange(BUDGET, code, VERIFIER).value().accounts().equals(GRANTED))),
        new Check(
            "It refuses a code that belongs to another app.",
            with(defect, (server, code) -> server.exchange(LOANS, code, VERIFIER).isRefused())),
        new Check(
            "It gives no token for a consent that was withdrawn.",
            with(
                defect,
                (server, code) ->
                    !server.withdraw(code).isRefused()
                        && server.exchange(BUDGET, code, VERIFIER).isRefused())));
  }

  private interface Question {
    boolean holds(Server server, String code);
  }

  /// Asks a server that has just issued a code.
  private static boolean with(Defect defect, Question question) {
    var server = alone(defect);
    var request = server.push(BUDGET, ASKED, Server.challenge(VERIFIER)).value();
    return question.holds(server, server.grant(request, GRANTED).value());
  }

  private static Server alone(Defect defect) {
    return new Server(defect, new Directory(new Evidence()));
  }

  private static String gives(Set<String> accounts) {
    return "Gives " + list(accounts);
  }

  /// `accounts` in words.
  static String list(Set<String> accounts) {
    return String.join(" and ", new TreeSet<>(accounts));
  }
}
