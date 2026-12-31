package dev.nthings.tessera.components;

import static dev.nthings.tessera.core.Elements.el;
import static dev.nthings.tessera.core.Elements.text;
import static dev.nthings.tessera.support.HtmlAssertions.assertThat;
import static dev.nthings.tessera.support.RenderedPage.renderMain;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.Role;
import dev.nthings.tessera.core.SvgPath;
import dev.nthings.tessera.core.SvgTag;
import dev.nthings.tessera.support.Diagnostics;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Icon and SVG tags")
class IconTest {
  @Test
  @DisplayName("a stroked icon draws its shapes on a 24-unit grid in currentColor, hidden from AT")
  void drawsStrokedIcons() {
    var page =
        renderMain(
            Icon.stroked(
                20,
                Icon.path("M4 11a9 9 0 0 1 9 9"),
                Icon.circle(5, 19, 1),
                Icon.rect(3, 3, 18, 18, 2),
                Icon.ellipse(12, 12, 4, 2.5),
                Icon.line(1, 2, 3, 4),
                Icon.polyline("9 18 15 12 9 6"),
                Icon.polygon("1 1 2 2 1 2")));

    var icon = page.element("main > svg");
    assertThat(icon.attr("width")).isEqualTo("20");
    assertThat(icon.attr("viewBox")).isEqualTo("0 0 24 24");
    assertThat(icon.attr("stroke")).isEqualTo("currentColor");
    assertThat(icon.attr("stroke-width")).isEqualTo("2");
    assertThat(icon.attr("fill")).isEqualTo("none");
    assertThat(icon.attr("aria-hidden")).isEqualTo("true");
    assertThat(icon.children())
        .extracting(child -> child.tagName())
        .containsExactly("path", "circle", "rect", "ellipse", "line", "polyline", "polygon");
    assertThat(icon.selectFirst("rect").attr("rx")).isEqualTo("2");
    assertThat(icon.selectFirst("ellipse").attr("ry")).isEqualTo("2.5");
  }

  @Test
  @DisplayName("a meaningful icon can be named as an image")
  void namesMeaningfulIcons() {
    var page =
        renderMain(
            Icon.stroked(16, Icon.circle(12, 12, 9))
                .ariaHidden(false)
                .role(Role.IMG)
                .ariaLabel("Status"));

    var icon = page.element("main > svg");
    assertThat(icon.attr("role")).isEqualTo("img");
    assertThat(icon.attr("aria-label")).isEqualTo("Status");
    assertThat(icon.attr("aria-hidden")).isNotEqualTo("true");
  }

  @Test
  @DisplayName("gradients, symbols, text and titles keep their SVG names, case included")
  void writesDiagramTags() {
    var page =
        renderMain(
            Icon.svg(100, 40)
                .ariaHidden(false)
                .role(Role.IMG)
                .ariaLabel("Logo")
                .children(
                    el(SvgTag.TITLE).child(text("Logo")),
                    el(SvgTag.DESC).child(text("A mark and a word")),
                    el(SvgTag.DEFS)
                        .children(
                            el(SvgTag.LINEAR_GRADIENT)
                                .id(ElementRef.page("fade"))
                                .children(
                                    el(SvgTag.STOP).attr("offset", "0"),
                                    el(SvgTag.STOP).attr("offset", "1")),
                            el(SvgTag.RADIAL_GRADIENT).id(ElementRef.page("glow")),
                            el(SvgTag.CLIP_PATH)
                                .id(ElementRef.page("clip"))
                                .child(Icon.rect(0, 0, 40, 40, 4)),
                            el(SvgTag.MASK).id(ElementRef.page("mask")),
                            el(SvgTag.PATTERN).id(ElementRef.page("dots")),
                            el(SvgTag.MARKER).id(ElementRef.page("arrow")),
                            el(SvgTag.SYMBOL)
                                .id(ElementRef.page("mark"))
                                .attr("viewBox", "0 0 24 24")
                                .child(Icon.circle(12, 12, 10))),
                    el(SvgTag.USE).attr("href", "#mark").attr("width", "40"),
                    el(SvgTag.TEXT)
                        .attr("x", "48")
                        .attr("y", "26")
                        .children(text("tess"), el(SvgTag.TSPAN).child(text("era")))));

    assertThat(page.html())
        .contains("<linearGradient", "</linearGradient>", "<radialGradient", "<clipPath")
        .contains("<title>Logo</title>", "<tspan>era</tspan>", "<use href=\"#mark\"");
    assertThat(page.element("main svg text").text()).isEqualTo("tessera");
  }

  @Test
  @DisplayName("shapes paint, clip, mask and filter with elements defined beside them")
  void referencesPaintServers() {
    var gradient = ElementRef.scoped("halo");
    var clip = ElementRef.scoped("bounds");
    var mask = ElementRef.scoped("fade");
    var filter = ElementRef.scoped("glow");
    var page =
        renderMain(
            Icon.svg(24, 24)
                .children(
                    el(SvgTag.DEFS)
                        .children(
                            el(SvgTag.RADIAL_GRADIENT).id(gradient),
                            el(SvgTag.CLIP_PATH).id(clip),
                            el(SvgTag.MASK).id(mask),
                            el(SvgTag.FILTER)
                                .id(filter)
                                .child(el(SvgTag.FE_MERGE).child(el(SvgTag.FE_MERGE_NODE)))),
                    Icon.circle(12, 12, 9)
                        .fill(gradient)
                        .stroke(gradient)
                        .clipPath(clip)
                        .mask(mask)
                        .filter(filter)));

    var circle = page.element("circle");
    var painted =
        Map.of(
            "fill", "radialGradient",
            "stroke", "radialGradient",
            "clip-path", "clipPath",
            "mask", "mask",
            "filter", "filter");
    painted.forEach((attribute, tag) ->
        assertThat(circle.attr(attribute))
            .isEqualTo("url(#" + page.element("defs > " + tag).id() + ")"));
  }

  @Test
  @DisplayName("paths, markers and text on a path find each other by id")
  void pathsAndMarkersResolveLocalIdsAndSnapshotCoordinates() {
    var arrow =
        el(SvgTag.MARKER)
            .id(ElementRef.scoped("tip"))
            .child(SvgPath.from(0, 0).lineTo(6, 3).lineTo(0, 6).close().path());
    var builder = SvgPath.horizontal(1, 2, 10, 20);
    var path =
        builder
            .path()
            .id(ElementRef.scoped("flow"))
            .markerStart(arrow.ref())
            .markerMid(arrow.ref())
            .markerEnd(arrow.ref());
    var label = el(SvgTag.TEXT).child(el(SvgTag.TEXT_PATH).href(path.ref()).text("Compile"));
    var page =
        renderMain(
            Icon.svg(100, 100)
                .children(
                    path, label, el(SvgTag.DEFS).child(arrow), builder.lineTo(10, 30).path()));
    var id = page.element("marker").id();
    var link = page.element("svg > path");
    assertThat(link.attr("d")).isEqualTo("M1 2C5.5 2 5.5 20 10 20");
    for (var where : List.of("start", "mid", "end")) {
      assertThat(link.attr("marker-" + where)).isEqualTo("url(#" + id + ")");
    }
    assertThat(page.element("textPath").attr("href")).isEqualTo("#" + link.id());
    assertThatIllegalArgumentException().isThrownBy(() -> builder.lineTo(Double.NaN, 1));
  }

  @Test
  @DisplayName("a gradient outside svg is reported")
  void reportsDiagramTagsOutsideSvg() {
    assertThat(Diagnostics.rules(() -> renderMain(el(SvgTag.LINEAR_GRADIENT))))
        .containsExactly("svg-namespace");
  }
}
