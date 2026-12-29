package dev.nthings.tessera.browser;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.microsoft.playwright.options.AriaRole;
import com.sun.net.httpserver.SimpleFileServer;
import dev.nthings.tessera.publish.SiteWriter;
import java.net.InetSocketAddress;
import java.nio.file.Path;
import org.junit.jupiter.api.io.TempDir;

class BundleDistributionIT {
  @BothEngines
  void aStaticHostServesDeepLinksAndBothWebImages(Session session, @TempDir Path output) {
    var site = output.resolve("shop");
    SiteWriter.writeToDirectory(session.fixture().site(), site);
    var host =
        SimpleFileServer.createFileServer(
            new InetSocketAddress("127.0.0.1", 0), site, SimpleFileServer.OutputLevel.NONE);
    host.start();
    try {
      session.page().navigate("http://127.0.0.1:" + host.getAddress().getPort() + "/guide/");
      session.button("Second increment").click();
      assertThat(session.text("Second count: 1")).isVisible();
      session.role(AriaRole.LINK, "Return to the static home").click();
      session.button("Increment").click();
      assertThat(session.text("Count: 1")).isVisible();
    } finally {
      host.stop(0);
    }
  }
}
