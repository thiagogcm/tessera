package dev.nthings.tessera.cli.browser;

import com.microsoft.playwright.Page;
import com.microsoft.playwright.PlaywrightException;
import com.microsoft.playwright.Route;
import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.cli.browser.JourneyPlan.Step;
import dev.nthings.tessera.cli.browser.JourneyReport.Transfer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/// The requests of a journey to the site, by the resource names of its starting page. Keep paths
/// and raw requests inside the worker.
final class JourneyNetwork {
  private record Match(String path, int status) {}

  private static final class Exchange {
    final int started;
    final String path;
    final String type;
    @Nullable Integer completed;
    int status;
    boolean simulated;
    boolean failed;

    Exchange(int started, String path, String type) {
      this.started = started;
      this.path = path;
      this.type = type;
    }

    @Nullable Integer bytes(com.microsoft.playwright.Request request) {
      if (completed == null || failed || simulated) {
        return null;
      }
      try {
        var size = request.sizes().responseBodySize;
        return size < 0 ? null : size;
      } catch (PlaywrightException unavailable) {
        return null;
      }
    }
  }

  private final Map<String, String> paths;
  private final Map<String, Asset> files;
  private final Map<com.microsoft.playwright.Request, Exchange> exchanges = new LinkedHashMap<>();
  private final List<Match> failures = new ArrayList<>();
  private final List<Match> completed = new ArrayList<>();
  private int step;

  JourneyNetwork(Map<String, String> paths, Map<String, Asset> files) {
    this.paths = paths;
    this.files = files;
  }

  private List<String> resources(String path) {
    return paths.entrySet().stream()
        .filter(resource -> resource.getValue().equals(path))
        .map(Map.Entry::getKey)
        .toList();
  }

  private Match match(Step action) {
    return new Match(
        paths.getOrDefault(action.get("resource"), action.get("path")), action.status());
  }

  void arm(Step action) {
    failures.add(match(action));
  }

  boolean unusedFailure() {
    return !failures.isEmpty();
  }

  void await(Page page, Step action) {
    var wanted = match(action);
    page.waitForCondition(() -> completed.contains(wanted));
    completed.remove(wanted);
  }

  void begin(int index) {
    step = index;
  }

  void observe(Page page, LocalBrowser local) {
    page.onRequest(request -> {
      var path = local.path(request.url());
      if (path != null) {
        exchanges.put(
            request,
            new Exchange(step, path, path.endsWith(".wasm") ? "wasm" : request.resourceType()));
      }
    });
    page.route(
        "**/*",
        route -> {
          var request = route.request();
          if (local.path(request.url()) == null) {
            route.abort();
            return;
          }
          var exchange = exchanges.get(request);
          if (exchange != null) {
            for (var failure : List.copyOf(failures)) {
              if (exchange.path.equals(failure.path())) {
                failures.remove(failure);
                // Integrity rejection can hide the response from Playwright.
                exchange.status = failure.status();
                exchange.simulated = true;
                route.fulfill(new Route.FulfillOptions().setStatus(failure.status()).setBody(""));
                return;
              }
            }
          }
          route.resume();
        });
    page.onResponse(response -> {
      var exchange = exchanges.get(response.request());
      if (exchange != null && !exchange.simulated) {
        exchange.status = response.status();
      }
    });
    page.onRequestFinished(request -> finish(request, false));
    page.onRequestFailed(request -> finish(request, true));
  }

  private void finish(com.microsoft.playwright.Request request, boolean failed) {
    var exchange = exchanges.get(request);
    if (exchange != null) {
      exchange.completed = step;
      exchange.failed = failed;
      completed.add(new Match(exchange.path, exchange.status));
    }
  }

  List<Transfer> observations() {
    // Calling sizes can dispatch more events. Freeze the observed requests before querying the
    // driver.
    var result = new ArrayList<Transfer>();
    for (var entry : List.copyOf(exchanges.entrySet())) {
      var exchange = entry.getValue();
      var asset = files.get(LocalBrowser.decode(exchange.path));
      result.add(
          new Transfer(
              exchange.started,
              exchange.completed,
              exchange.type,
              resources(exchange.path),
              asset == null ? null : asset.byteLength(),
              exchange.bytes(entry.getKey()),
              exchange.status,
              exchange.simulated,
              exchange.failed));
    }
    return result;
  }
}
