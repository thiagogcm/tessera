package dev.nthings.tessera.cli.browser;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.PlaywrightException;
import com.microsoft.playwright.TimeoutError;
import com.microsoft.playwright.options.ReducedMotion;
import com.microsoft.playwright.options.ServiceWorkerPolicy;
import dev.nthings.tessera.cli.protocol.Packaged;
import dev.nthings.tessera.cli.protocol.Reply;
import dev.nthings.tessera.cli.protocol.Request.Profile;
import dev.nthings.tessera.cli.publication.Publications.Snapshot;
import dev.nthings.tessera.document.PageAddress;
import dev.nthings.tessera.site.CompiledSite;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;
import org.jspecify.annotations.Nullable;

/// One fixed window of browser-side observation. No messages or pixel data cross into the report.
public final class BrowserProfile {
  private BrowserProfile() {}

  private record Distribution(long count, double median, double p95, double max) {
    String describe() {
      return String.format(
          Locale.ROOT, "median %.2f ms, p95 %.2f ms, max %.2f ms", median, p95, max);
    }
  }

  private record Series(long count, double perSecond, @Nullable Distribution intervalsMs) {
    String describe() {
      return String.format(Locale.ROOT, "%d (%.1f/s)", count, perSecond)
          + (intervalsMs == null ? "" : ", intervals " + intervalsMs.describe());
    }
  }

  private record Worker(
      int id,
      long sent,
      long received,
      long outputBytes,
      @Nullable Distribution roundTripMs,
      @Nullable Distribution computeMs,
      @Nullable Distribution overheadMs) {}

  private record Group(
      long id,
      int partitions,
      long steps,
      double stepsPerSecond,
      Series batches,
      @Nullable Distribution completionMs) {}

  private record Metrics(
      Series animation,
      Series canvasWrites,
      Series writesAfterBatch,
      @Nullable Distribution callbackMs,
      List<Worker> workers,
      List<Group> groups) {}

  private record Result(
      @Nullable Snapshot snapshot,
      String route,
      String engine,
      String engineVersion,
      int width,
      int height,
      int warmupMs,
      int durationMs,
      boolean uncapped,
      Metrics metrics) {
    String describe() {
      var text = new StringBuilder();
      if (snapshot != null) {
        text.append(snapshot.describe()).append('\n');
      }
      text.append(
          String.format(
              Locale.ROOT,
              "%s  %s %s%s  %d×%d  %d ms warmup, %d ms sample",
              route,
              engine,
              engineVersion,
              uncapped ? " (uncapped)" : "",
              width,
              height,
              warmupMs,
              durationMs));
      text.append("\nAnimation opportunities  ").append(metrics.animation.describe());
      text.append("\nCanvas write intervals  ").append(metrics.canvasWrites.describe());
      if (metrics.callbackMs != null) {
        text.append("\nAnimation callback  ").append(metrics.callbackMs.describe());
      }
      if (!metrics.groups.isEmpty()) {
        text.append("\nCanvas writes following a batch  ")
            .append(metrics.writesAfterBatch.describe());
      }
      for (var group : metrics.groups) {
        text.append("\nGroup ")
            .append(group.id)
            .append("  ")
            .append(group.partitions)
            .append(" partitions, ")
            .append(group.stepsPerSecond)
            .append(" steps/s, batches ")
            .append(group.batches.describe());
        if (group.completionMs != null) {
          text.append("\n  Batch completion  ").append(group.completionMs.describe());
        }
      }
      for (var worker : metrics.workers) {
        text.append("\nWorker ")
            .append(worker.id)
            .append("  ")
            .append(worker.sent)
            .append(" sent, ")
            .append(worker.received)
            .append(" received");
        if (worker.roundTripMs != null) {
          text.append(", ")
              .append(worker.outputBytes)
              .append(" output bytes\n  Round trip  ")
              .append(worker.roundTripMs.describe());
        }
        if (worker.computeMs != null && worker.overheadMs != null) {
          text.append("\n  Computation  ")
              .append(worker.computeMs.describe())
              .append("\n  Other time including queues  ")
              .append(worker.overheadMs.describe());
        }
      }
      return text.append("\nBrowser observations exclude physical display and GPU timings.")
          .toString();
    }
  }

  /// Samples a compiled route without changing the publication.
  public static Reply run(Profile request, CompiledSite site, @Nullable Snapshot snapshot) {
    var options =
        new Browser.NewPageOptions()
            .setViewportSize(request.width(), request.height())
            .setReducedMotion(ReducedMotion.NO_PREFERENCE)
            .setServiceWorkers(ServiceWorkerPolicy.BLOCK);
    List<String> arguments =
        request.uncapped()
            ? List.of("--disable-frame-rate-limit", "--disable-gpu-vsync")
            : List.of();
    try (var local = LocalBrowser.open(request.engine(), site, arguments);
        var page = local.browser().newPage(options)) {
      var route = PageAddress.of(request.route()).documentUri();
      var address = local.siteUrl() + route.toASCIIString();
      page.setDefaultTimeout(10000);
      page.addInitScript(Packaged.source("browser/profile.js"));
      page.route(
          "**/*",
          routeRequest -> {
            if (local.path(routeRequest.request().url()) == null) {
              routeRequest.abort();
            } else {
              routeRequest.resume();
            }
          });
      var errors = new AtomicInteger();
      page.onPageError(_ -> errors.incrementAndGet());
      var response = page.navigate(address);
      if (response == null || !response.ok()) {
        throw new Refusal(4, "browser.navigation", "Could not load " + route);
      }
      ready(page, request.ready());
      var observations =
          page.evaluate(
              "args => window[Symbol.for('tessera.profile')](...args)",
              List.of(request.warmupMs(), request.durationMs()));
      if (errors.get() != 0) {
        throw new Refusal(
            4, "browser.script", "Page scripts reported " + errors.get() + " uncaught errors.");
      }
      if (!page.url().equals(address) && !page.url().startsWith(address + "#")) {
        throw new Refusal(4, "browser.navigation", "The page left the profiled route.");
      }
      var metrics = Packaged.JSON.fromJson(Packaged.JSON.toJsonTree(observations), Metrics.class);
      var report =
          new Result(
              snapshot,
              route.toString(),
              request.engine(),
              local.browser().version(),
              request.width(),
              request.height(),
              request.warmupMs(),
              request.durationMs(),
              request.uncapped(),
              metrics);
      return Reply.ok(report, report.describe());
    } catch (Refusal refusal) {
      return refusal.reply();
    } catch (PlaywrightException failure) {
      return Reply.fail(4, "browser.failed", String.valueOf(failure.getMessage()), List.of());
    }
  }

  private static void ready(Page page, String selector) {
    if (!selector.isBlank()) {
      try {
        page.locator("css=" + selector).first().waitFor();
      } catch (TimeoutError missing) {
        throw new Refusal(3, "selector.ready", "Timed out waiting for " + selector + ".");
      }
    }
  }
}
