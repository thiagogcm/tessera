package dev.nthings.tessera.browser;

import dev.nthings.tessera.internal.dom.Dom;
import dev.nthings.tessera.internal.mount.MountedRoot;
import org.graalvm.webimage.api.JSObject;
import org.jspecify.annotations.Nullable;

/// String values in [BrowserServices#localStorage()] or [BrowserServices#sessionStorage()]. Each
/// call checks access anew. Operations are synchronous and do not request a render. Closing the
/// root ends access through this handle and leaves stored data alone.
public final class BrowserStorage {
  private final MountedRoot root;
  private final String area;

  BrowserStorage(MountedRoot root, String area) {
    this.root = root;
    this.area = area;
  }

  /// A key may be missing only when access succeeded.
  public sealed interface Read permits Present, Missing, Failure {}

  /// The stored string, including the empty string.
  public record Present(String value) implements Read {}

  /// The store was readable and had no entry for this key.
  public record Missing() implements Read {}

  /// The outcome of a write or removal.
  public sealed interface Change permits Success, Failure {}

  /// The write or removal succeeded. Removing an absent key also succeeds.
  public record Success() implements Change {}

  /// The browser could not complete the operation.
  public record Failure(Reason reason, String message) implements Read, Change {}

  /// Categories a caller can act on without parsing a browser-specific message.
  public enum Reason {
    DENIED,
    QUOTA,
    UNEXPECTED
  }

  /// Reads one key, preserving both missing keys and failures.
  public Read read(String key) {
    var result = access("getItem", key, null);
    if (Dom.flag(result, "failed")) {
      return failure(result);
    }
    return Dom.flag(result, "missing") ? new Missing() : new Present(Dom.string(result, "value"));
  }

  /// Replaces a value in one `setItem` call so a quota failure leaves the prior value intact.
  public Change write(String key, String value) {
    root.requireOutsideExpansion();
    return change(access("setItem", key, value));
  }

  /// Removes one key. Other entries are untouched.
  public Change remove(String key) {
    root.requireOutsideExpansion();
    return change(access("removeItem", key, null));
  }

  private JSObject access(String method, String key, @Nullable String value) {
    root.requireOpen();
    return Dom.storage(area, method, key, value);
  }

  private static Change change(JSObject result) {
    return Dom.flag(result, "failed") ? failure(result) : new Success();
  }

  private static Failure failure(JSObject result) {
    var reason =
        switch (Dom.string(result, "name")) {
          case "SecurityError", "NotAllowedError" -> Reason.DENIED;
          case "QuotaExceededError" -> Reason.QUOTA;
          default -> Reason.UNEXPECTED;
        };
    return new Failure(reason, Dom.string(result, "message"));
  }
}
