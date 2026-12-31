package dev.nthings.tessera.cli.browser;

import dev.nthings.tessera.cli.protocol.Reply;
import java.util.List;

/// Ends browser work with a reply that tells the caller what to change.
final class Refusal extends RuntimeException {
  private static final long serialVersionUID = 1L;
  private final transient Reply reply;

  Refusal(Reply reply) {
    super(reply.text(), null, false, false);
    this.reply = reply;
  }

  Refusal(int exit, String code, String message) {
    this(Reply.fail(exit, code, message, List.of()));
  }

  Reply reply() {
    return reply;
  }
}
