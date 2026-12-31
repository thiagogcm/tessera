package dev.nthings.tessera.browser;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import com.microsoft.playwright.options.ColorScheme;
import com.microsoft.playwright.options.ForcedColors;
import com.microsoft.playwright.options.ReducedMotion;
import org.junit.jupiter.api.DisplayName;

@DisplayName("Media preferences")
class MediaPreferencesIT {
  @BothEngines
  void changesBelongToTheActiveQueryAndPanel(Session session) {
    var page = session.page();
    page.emulateMedia(
        new Page.EmulateMediaOptions()
            .setColorScheme(ColorScheme.LIGHT)
            .setForcedColors(ForcedColors.NONE)
            .setReducedMotion(ReducedMotion.NO_PREFERENCE));
    session.open("/lifecycle/");
    var panel = session.role(AriaRole.REGION, "Panel");
    assertThat(panel.getByText("Motion allowed")).isVisible();
    assertThat(panel.getByText("System dark mode off")).isVisible();
    session.assertList("Activity");

    page.emulateMedia(new Page.EmulateMediaOptions().setColorScheme(ColorScheme.DARK));
    assertThat(panel.getByText("System dark mode on")).isVisible();
    page.emulateMedia(new Page.EmulateMediaOptions().setColorScheme(ColorScheme.DARK));
    session.field("Track forced colors").check();
    assertThat(panel.getByText("Forced colors off")).isVisible();
    page.emulateMedia(
        new Page.EmulateMediaOptions()
            .setColorScheme(ColorScheme.LIGHT)
            .setForcedColors(ForcedColors.ACTIVE));
    assertThat(panel.getByText("Forced colors on")).isVisible();
    session.assertList("Activity", "System dark mode on", "Forced colors on");

    session.button("Freeze reading").click();
    assertThat(session.button("Resume reading")).isVisible();
    page.emulateMedia(
        new Page.EmulateMediaOptions()
            .setForcedColors(ForcedColors.NONE)
            .setReducedMotion(ReducedMotion.REDUCE));
    assertThat(panel.getByText("Motion reduced")).isVisible();
    assertThat(panel.getByText("Forced colors on")).isVisible();
    session.button("Resume reading").click();
    assertThat(panel.getByText("Forced colors off")).isVisible();
    session.field("Track forced colors").uncheck();
    assertThat(panel.getByText("System dark mode off")).isVisible();

    session.button("Close").click();
    session.assertList(
        "Activity", "System dark mode on", "Forced colors on", "Motion reduced", "panel closed");
    page.emulateMedia(
        new Page.EmulateMediaOptions()
            .setColorScheme(ColorScheme.DARK)
            .setReducedMotion(ReducedMotion.NO_PREFERENCE));
    session.button("Reopen panel").click();
    assertThat(panel.getByText("Motion allowed")).isVisible();
    assertThat(panel.getByText("System dark mode on")).isVisible();
    page.emulateMedia(new Page.EmulateMediaOptions().setColorScheme(ColorScheme.LIGHT));
    assertThat(panel.getByText("System dark mode off")).isVisible();
    session.assertList(
        "Activity",
        "System dark mode on",
        "Forced colors on",
        "Motion reduced",
        "panel closed",
        "System dark mode off");
  }

  @BothEngines
  void reducedMotionSkipsTheDelayAndEndsAPendingWaitOnce(Session session) {
    var page = session.page();
    page.clock().install();
    page.emulateMedia(new Page.EmulateMediaOptions().setReducedMotion(ReducedMotion.REDUCE));
    session.open("/lifecycle/");
    var panel = session.role(AriaRole.REGION, "Panel");
    assertThat(panel.getByText("Motion reduced")).isVisible();
    var next = session.button("Next slide");
    next.click();
    assertThat(panel.getByText("Slide 2")).isVisible();

    page.emulateMedia(new Page.EmulateMediaOptions().setReducedMotion(ReducedMotion.NO_PREFERENCE));
    assertThat(panel.getByText("Motion allowed")).isVisible();
    next.click();
    assertThat(panel.getByText("Advancing soon")).isVisible();
    page.emulateMedia(new Page.EmulateMediaOptions().setReducedMotion(ReducedMotion.REDUCE));
    assertThat(panel.getByText("Slide 3")).isVisible();
    page.clock().runFor(4_000);
    next.click();
    assertThat(panel.getByText("Slide 4")).isVisible();
    session.assertList(
        "Activity", "Slide 2", "Motion allowed", "Motion reduced", "Slide 3", "Slide 4");
  }
}
