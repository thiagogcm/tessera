package dev.nthings.tessera.cli.browser;

import com.microsoft.playwright.Page;
import com.microsoft.playwright.PlaywrightException;
import com.microsoft.playwright.Route;
import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.cli.browser.JourneyPlan.Step;
import dev.nthings.tessera.document.PageAddress;
import dev.nthings.tessera.site.CompiledSite;
import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/// Resolve names once against the starting page. Keep paths and raw requests inside the worker.
final class JourneyNetwork {
  record Observation(
      int startedStep,
      @Nullable Integer completedStep,
      String type,
      List<String> resources,
      @Nullable Integer publishedBytes,
      @Nullable Integer encodedBodyBytes,
      int status,
      boolean simulated,
      boolean failed) {}

  private record Match(String path, int status) {}

  private static final class Transfer {
    final int started;
    final String path;
    final String type;
    @Nullable Integer completed;
    int status;
    boolean simulated;
    boolean failed;

    Transfer(int started, String path, String type) {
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

  private final Map<String, String> paths = new LinkedHashMap<>();
  private final Map<String, List<String>> names = new LinkedHashMap<>();
  private final Map<String, Asset> files;
  private final Map<com.microsoft.playwright.Request, Transfer> transfers = new LinkedHashMap<>();
  private final List<Match> failures = new ArrayList<>();
  private final List<Match> completed = new ArrayList<>();
  private int step;

  JourneyNetwork(CompiledSite site, PageAddress address) {
    files = site.assets();
    for (var bundle : site.bundles()) {
      if (address.outputPath().value().equals(bundle.page())) {
        bundle
            .resources()
            .forEach((id, path) -> {
              var url = Objects.requireNonNull(files.get(path)).url();
              if (paths.putIfAbsent(id, url) == null) {
                names.computeIfAbsent(url, _ -> new ArrayList<>()).add(id);
              }
            });
      }
    }
  }

  List<String> resources() {
    return List.copyOf(paths.keySet());
  }

  void validate(JourneyPlan plan) {
    int index = 0;
    for (var action : plan.steps()) {
      index++;
      var resource = action.get("resource");
      if (!resource.isEmpty() && !paths.containsKey(resource)) {
        throw new IllegalArgumentException(
            "Unknown resource for this route at step "
                + index
                + ". Available resources "
                + paths.keySet());
      }
    }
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

  void observe(Page page, String origin) {
    page.onRequest(request -> {
      if (request.url().startsWith(origin + "/")) {
        var path = URI.create(request.url()).getRawPath();
        transfers.put(
            request,
            new Transfer(step, path, path.endsWith(".wasm") ? "wasm" : request.resourceType()));
      }
    });
    page.route(
        "**/*",
        route -> {
          var request = route.request();
          if (!request.url().startsWith(origin + "/")) {
            route.abort();
            return;
          }
          var transfer = transfers.get(request);
          if (transfer != null) {
            for (var failure : List.copyOf(failures)) {
              if (transfer.path.equals(failure.path())) {
                failures.remove(failure);
                // Integrity rejection can hide the response from Playwright.
                transfer.status = failure.status();
                transfer.simulated = true;
                route.fulfill(new Route.FulfillOptions().setStatus(failure.status()).setBody(""));
                return;
              }
            }
          }
          route.resume();
        });
    page.onResponse(response -> {
      var transfer = transfers.get(response.request());
      if (transfer != null && !transfer.simulated) {
        transfer.status = response.status();
      }
    });
    page.onRequestFinished(request -> finish(request, false));
    page.onRequestFailed(request -> finish(request, true));
  }

  private void finish(com.microsoft.playwright.Request request, boolean failed) {
    var transfer = transfers.get(request);
    if (transfer != null) {
      transfer.completed = step;
      transfer.failed = failed;
      completed.add(new Match(transfer.path, transfer.status));
    }
  }

  List<Observation> observations() {
    // Calling sizes can dispatch more events. Freeze the observed requests before querying the
    // driver.
    var result = new ArrayList<Observation>();
    for (var entry : List.copyOf(transfers.entrySet())) {
      var transfer = entry.getValue();
      var asset = files.get(URI.create("http://localhost" + transfer.path).getPath());
      result.add(
          new Observation(
              transfer.started,
              transfer.completed,
              transfer.type,
              names.getOrDefault(transfer.path, List.of()),
              asset == null ? null : asset.byteLength(),
              transfer.bytes(entry.getKey()),
              transfer.status,
              transfer.simulated,
              transfer.failed));
    }
    return result;
  }
}
