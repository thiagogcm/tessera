package dev.nthings.tessera.browser;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Playwright;
import com.microsoft.playwright.assertions.PlaywrightAssertions;
import dev.nthings.tessera.browser.example.PublishedWeb;
import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.page.CompiledPage;
import dev.nthings.tessera.publish.SitePreviewServer;
import dev.nthings.tessera.site.CompiledSite;
import java.net.URI;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.extension.AfterTestExecutionCallback;
import org.junit.jupiter.api.extension.Extension;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.extension.ParameterContext;
import org.junit.jupiter.api.extension.ParameterResolver;
import org.junit.jupiter.api.extension.TestTemplateInvocationContext;
import org.junit.jupiter.api.extension.TestTemplateInvocationContextProvider;

/// Shared browser fixture for every Wasm browser test in the failsafe JVM.
///
/// One [Fixture] per JVM compiles the showcase site from the images the build produced, serves it
/// with its deployment headers, and launches each engine once, on first use. Each test gets a fresh
/// browser context through its [Session].
final class BrowserSuite implements TestTemplateInvocationContextProvider {
  private static final ExtensionContext.Namespace NAMESPACE =
      ExtensionContext.Namespace.create(BrowserSuite.class);

  /// Assertions wait for the Java entry to load, compile and mount.
  private static final double ASSERTION_TIMEOUT = 15_000;

  @Override
  public boolean supportsTestTemplate(ExtensionContext context) {
    return true;
  }

  @Override
  public Stream<TestTemplateInvocationContext> provideTestTemplateInvocationContexts(
      ExtensionContext context) {
    var engines =
        context.getRequiredTestMethod().isAnnotationPresent(BothEngines.class)
            ? List.of("chromium", "firefox")
            : List.of("chromium");
    return engines.stream().map(Invocation::new);
  }

  /// The fixture shared by every test class in this JVM.
  static Fixture fixture(ExtensionContext context) {
    return context
        .getRoot()
        .getStore(NAMESPACE)
        .computeIfAbsent(Fixture.class, _ -> new Fixture(), Fixture.class);
  }

  /// Compiled sites, their servers, Playwright and one browser per engine.
  static final class Fixture implements AutoCloseable {
    private final Path build = Path.of(System.getProperty("wasm.build"));
    private final boolean sources = Boolean.getBoolean("tessera.sources");
    private final Playwright playwright;
    private final Map<String, Browser> browsers = new HashMap<>();
    private final CompiledSite site;
    private final SitePreviewServer server;
    private @Nullable SitePreviewServer rootServer;
    private @Nullable SitePreviewServer projectServer;
    private @Nullable CompiledPage embedded;
    private @Nullable CompiledPage embeddedSampler;

    Fixture() {
      PlaywrightAssertions.setDefaultAssertionTimeout(ASSERTION_TIMEOUT);
      site = compile("/assets/demo");
      server = SitePreviewServer.start(site, 0);
      playwright = Playwright.create();
    }

    private CompiledSite compile(String assetBase) {
      return PublishedWeb.compile(build, assetBase, sources);
    }

    /// The showcase as [#server()] serves it, with its bundle files under `/assets/demo`.
    CompiledSite site() {
      return site;
    }

    /// The directory the build wrote the images and the published site to.
    Path build() {
      return build;
    }

    /// A compiler for pages of a test's own, which accepts the images of this build.
    Compiler pageCompiler() {
      return Compiler.forPage().withSources(sources);
    }

    /// The inline page that holds both entries.
    CompiledPage embedded() {
      var compiled = embedded;
      if (compiled == null) {
        compiled = PublishedWeb.embedded(build, sources);
        embedded = compiled;
      }
      return compiled;
    }

    /// The inline page that holds the sampler and its worker.
    CompiledPage embeddedSampler() {
      var compiled = embeddedSampler;
      if (compiled == null) {
        compiled = PublishedWeb.embeddedSampler(build, sources);
        embeddedSampler = compiled;
      }
      return compiled;
    }

    /// The fixture site, publishing its bundle files under `/assets/demo`.
    SitePreviewServer server() {
      return server;
    }

    /// The same site publishing its bundle files at the root asset base.
    SitePreviewServer rootServer() {
      var started = rootServer;
      if (started == null) {
        started = SitePreviewServer.start(compile("/"), 0);
        rootServer = started;
      }
      return started;
    }

    /// The same site published under `/project`.
    SitePreviewServer projectServer() {
      var started = projectServer;
      if (started == null) {
        var baseUrl = URI.create("https://user.example/project");
        started = SitePreviewServer.start(PublishedWeb.compile(build, baseUrl, sources), 0);
        projectServer = started;
      }
      return started;
    }

    Browser browser(String engine) {
      return browsers.computeIfAbsent(
          engine,
          name ->
              (name.equals("chromium") ? playwright.chromium() : playwright.firefox()).launch());
    }

    @Override
    public void close() {
      playwright.close();
      server.close();
      for (var started : Arrays.asList(rootServer, projectServer)) {
        if (started != null) {
          started.close();
        }
      }
    }
  }

  /// Opens the test's session in a browser context of its own, and checks and closes it afterwards.
  private record Invocation(String engine)
      implements TestTemplateInvocationContext, ParameterResolver, AfterTestExecutionCallback {
    @Override
    public String getDisplayName(int invocationIndex) {
      return engine;
    }

    @Override
    public List<Extension> getAdditionalExtensions() {
      return List.of(this);
    }

    @Override
    public boolean supportsParameter(ParameterContext parameter, ExtensionContext context) {
      return parameter.getParameter().getType() == Session.class;
    }

    @Override
    public Object resolveParameter(ParameterContext parameter, ExtensionContext context) {
      var fixture = fixture(context);
      var session = new Session(engine, fixture.browser(engine).newContext(), fixture);
      context.getStore(NAMESPACE).put(Session.class, session);
      return session;
    }

    @Override
    public void afterTestExecution(ExtensionContext context) {
      var session = context.getStore(NAMESPACE).remove(Session.class, Session.class);
      if (session == null) {
        return;
      }
      try {
        var failure = context.getExecutionException();
        if (failure.isEmpty()) {
          session.verify();
        } else if (!session.errors().isEmpty()) {
          failure.get().addSuppressed(new AssertionError("Page errors: " + session.errors()));
        }
      } finally {
        session.close();
      }
    }
  }
}
