package dev.nthings.tessera.browser;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.microsoft.playwright.options.AriaRole;
import java.util.ArrayList;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.DisplayName;

/// The showcase published at `https://user.example/project/`. The same images serve it: a live root
/// reads the path from the page.
@DisplayName("A live site under the path of its base URL")
class BasePathIT {

  @BothEngines
  @DisplayName("live links, images, requests and workers stay under the path")
  void staysUnderThePath(Session session) {
    var page = session.page();
    var origin = session.fixture().projectServer().baseUrl();
    Assertions.assertThat(origin).endsWith("/project");
    var requests = new ArrayList<String>();
    page.onRequest(request -> {
      if (request.url().startsWith("http")) {
        requests.add(request.url());
      }
    });

    page.navigate(origin + "/controls/live/");
    var mark = session.role(AriaRole.IMG, "Tessera mark");
    assertThat(mark).hasCSS("background-image", "url(\"" + origin + "/mark.svg\")");
    session.role(AriaRole.LINK, "Read the guide").click();
    assertThat(page).hasURL(origin + "/guide/");
    session.button("Second increment").click();
    assertThat(session.text("Second count: 1")).isVisible();

    page.navigate(origin + "/services/");
    session.button("Load greeting").click();
    assertThat(page.getByRole(AriaRole.STATUS)).hasText("Loaded: hello from tessera");
    assertThat(page.locator("audio")).hasAttribute("src", "/project/tone.wav");

    page.navigate(origin + "/workers/");
    session.field("Response times (ms)").fill("7 7");
    session.button("Estimate").click();
    assertThat(session.text("95% interval 7–7 ms")).isVisible();

    Assertions.assertThat(requests).allMatch(url -> url.startsWith(origin + "/"));
  }
}
