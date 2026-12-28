package dev.nthings.tessera.browser;

/// The outcome of [BrowserServices#fetchText(String, java.util.function.Consumer)] and
/// [BrowserServices#fetchBytes(String, java.util.function.Consumer)]: either [Ok] with the response
/// body, [HttpError] for a non-2xx HTTP response, or [NetworkError] when no HTTP response was
/// received.
///
/// @param <T> the type of a successful body
public sealed interface FetchResult<T>
    permits FetchResult.Ok, FetchResult.HttpError, FetchResult.NetworkError {

  /// The request succeeded with a 2xx status and `body`.
  record Ok<T>(T body) implements FetchResult<T> {}

  /// The server returned a non-2xx HTTP `status` with `body`, read as text.
  record HttpError<T>(int status, String body) implements FetchResult<T> {}

  /// The request failed before receiving an HTTP response (such as a network or CORS error).
  record NetworkError<T>(String message) implements FetchResult<T> {}
}
