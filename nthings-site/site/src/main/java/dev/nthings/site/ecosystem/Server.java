package dev.nthings.site.ecosystem;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/// An authorization server with the consents it manages, small enough to read. An app pushes a
/// request, the customer grants a part of it, and the app exchanges the code for a token. The bank
/// asks about each token it gets.
final class Server {
  /// What an app gets for a code.
  record Token(String value, Participant app, Set<String> accounts) {}

  /// What the bank gets to know about a token. Without `app`, the bank cannot tell whose it is.
  record Status(boolean active, Set<String> accounts, @Nullable Participant app) {
    static final Status INACTIVE = new Status(false, Set.of(), null);
  }

  private static final class Consent {
    final Participant app;
    final Set<String> asked;
    final String challenge;
    Set<String> granted = Set.of();
    boolean exchanged;
    boolean withdrawn;

    Consent(Participant app, Set<String> asked, String challenge) {
      this.app = app;
      this.asked = asked;
      this.challenge = challenge;
    }
  }

  private final Defect defect;
  private final Directory directory;
  private final Set<Participant> known;

  /// The consents by what stands for them: a request, a code or a token.
  private final Map<String, Consent> consents = new HashMap<>();

  Server(Defect defect, Directory directory) {
    this.defect = defect;
    this.directory = directory;
    known = defect == Defect.OLD_DIRECTORY ? directory.all() : Set.of();
  }

  /// Takes the request of `app` for `accounts`, and returns its name for the customer.
  Answer<String> push(Participant app, Set<String> accounts, String challenge) {
    var takesPart = defect == Defect.OLD_DIRECTORY ? known.contains(app) : directory.has(app);
    return takesPart
        ? Answer.given(keep("request", new Consent(app, accounts, challenge)))
        : Answer.refused("invalid_client");
  }

  /// Grants `accounts` of a request, and returns the code for the app.
  Answer<String> grant(String request, Set<String> accounts) {
    var consent = consents.remove(request);
    if (consent == null || !consent.asked.containsAll(accounts)) {
      return Answer.refused("invalid_request");
    }
    consent.granted = accounts;
    return Answer.given(keep("code", consent));
  }

  Answer<Token> exchange(Participant app, String code, String verifier) {
    var consent = consents.get(code);
    if (consent == null
        || consent.app != app
        || consent.exchanged
        || consent.withdrawn
        || !consent.challenge.equals(challenge(verifier))) {
      return Answer.refused("invalid_grant");
    }
    consent.exchanged = true;
    return Answer.given(new Token(keep("token", consent), app, consent.granted));
  }

  /// Withdraws the consent that `code` came from.
  Answer<Boolean> withdraw(String code) {
    var consent = consents.get(code);
    if (consent == null) {
      return Answer.refused("invalid_request");
    }
    consent.withdrawn = true;
    return Answer.given(true);
  }

  Status status(String token) {
    var consent = consents.get(token);
    if (consent == null || consent.withdrawn && defect != Defect.LATE_WITHDRAWAL) {
      return Status.INACTIVE;
    }
    return new Status(
        true,
        defect == Defect.WIDER_GRANT ? consent.asked : consent.granted,
        defect == Defect.LOOSE_TOKEN ? null : consent.app);
  }

  private String keep(String kind, Consent consent) {
    var name = kind + "-" + (consents.size() + 1);
    consents.put(name, consent);
    return name;
  }

  /// The S256 challenge of a verifier, from RFC 7636.
  static String challenge(String verifier) {
    try {
      var hash =
          MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII));
      return Base64.getUrlEncoder().withoutPadding().encodeToString(hash);
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }
}
