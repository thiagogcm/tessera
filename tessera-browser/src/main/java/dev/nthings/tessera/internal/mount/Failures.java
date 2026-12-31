package dev.nthings.tessera.internal.mount;

import dev.nthings.tessera.internal.dom.Dom;
import java.util.List;
import org.graalvm.webimage.api.ThrownFromJavaScript;

/// Readable browser reports for Java failures, which otherwise surface as opaque proxies.
public final class Failures {
  private Failures() {}

  /// `what` qualified with the browser root it happened in.
  public static String inRoot(String what, String hostId) {
    return what + " in browser root '" + hostId + "'";
  }

  /// Reports an application failure in `root` as a readable browser error.
  public static void report(String what, String hostId, RuntimeException failure) {
    Dom.reportError(inRoot(what + " failed", hostId) + ": " + describe(failure));
  }

  /// Runs application `work`, reporting its failure without rethrowing.
  public static void run(String what, String hostId, Runnable work) {
    try {
      work.run();
    } catch (RuntimeException failure) {
      report(what, hostId, failure);
    }
  }

  /// Runs `step`, collecting its failure so later steps still run.
  public static void attempt(List<RuntimeException> failures, Runnable step) {
    try {
      step.run();
    } catch (RuntimeException failure) {
      failures.add(failure);
    }
  }

  /// Reports collected failures as one browser error, if there are any.
  public static void reportAll(String what, String hostId, List<RuntimeException> failures) {
    if (failures.isEmpty()) {
      return;
    }
    var message = new StringBuilder(inRoot(what, hostId)).append(':');
    failures.forEach(failure -> message.append('\n').append(describe(failure)));
    Dom.reportError(message.toString());
  }

  /// The failure's type and message, followed by the portable diagnostics attached to it, such as
  /// the component path of a failed render callback.
  public static String describe(Throwable failure) {
    var text = new StringBuilder();
    if (!(failure instanceof ThrownFromJavaScript)) {
      text.append(failure.getClass().getName()).append(": ");
    }
    text.append(failure.getMessage());
    for (var context : failure.getSuppressed()) {
      text.append('\n').append(context.getMessage());
    }
    return text.toString();
  }
}
