package dev.nthings.tessera.showcase;

import dev.nthings.tessera.compiler.Asset;
import java.util.List;
import java.util.Locale;

/// Generated SVG artwork published as static site assets.
final class Art {

  static final String DOCS_BANNER = "/assets/docs-banner.svg";
  static final String DOCS_COMPACT = "/assets/docs-banner-compact.svg";
  static final String DOCS_SMALL = "/assets/docs-banner-small.svg";
  static final String MEDIA_BANNER = "/assets/media-card.svg";

  static final String COAST_SMALL = "/assets/coast-small.svg";
  static final String COAST = "/assets/coast.svg";

  private Art() {}

  static List<Asset> assets() {
    return List.of(
        Asset.text(COAST, coast(1080, 600)),
        Asset.text(COAST_SMALL, coast(540, 300)),
        Asset.text(DOCS_COMPACT, compactBanner()),
        Asset.text(DOCS_SMALL, banner("Tessera docs", 480, 192)),
        Asset.text(DOCS_BANNER, banner("Tessera docs", 1200, 480)),
        Asset.text(MEDIA_BANNER, banner("Media card", 600, 240)));
  }

  private static String openSvg(int viewWidth, int viewHeight, int width, int height) {
    return String.format(
        Locale.ROOT,
        "<svg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 %d %d' width='%d' height='%d'>",
        viewWidth,
        viewHeight,
        width,
        height);
  }

  // Keep the lantern centered on (720, 210) in the source coordinate system.
  private static String coast(int width, int height) {
    return openSvg(1080, 600, width, height)
        + """
          <defs>
            <linearGradient id="sky" x2="0" y2="1">
              <stop stop-color="#142c58"/><stop offset="1" stop-color="#ee9182"/>
            </linearGradient>
          </defs>
          <path fill="url(#sky)" d="M0 0h1080v600H0z"/>
          <circle cx="275" cy="356" r="108" fill="#ffd394"/>
          <path fill="#39446b" d="M0 340l118 18 68 42 126-5 105 39H0z"/>
          <path fill="#1d4864" d="M0 426h1080v174H0z"/>
          <path stroke="#efaf93" stroke-width="5" d="M190 440h160m-127 15h150m-194 18h112m-50 21h90m-147 22h69"/>
          <path fill="#faf1dc" fill-opacity=".3" d="M715 210L0 100v188z"/>
          <path fill="#f9dfbc" d="M690 240h60l25 171H665z"/>
          <path fill="#c14b49" d="M683 287h74l7 45h-88z"/>
          <path fill="#24304e" d="M720 140l-55 44h110zm-39 40h78v60h-78zm-18 54h114v13H663zm47 128h20v40h-20z"/>
          <path fill="#ffdf72" d="M692 190h56v40h-56z"/>
          <path fill="#172741" d="M1080 352L850 367l-66 34-112-4-65 63-114 42-86 98h673z"/>
          <path fill="#31526d" d="M1080 482l-226-35-121 81-123 17-66 55h536z"/>
        </svg>
        """;
  }

  /// The title wraps into two lines on the narrow cover.
  private static String compactBanner() {
    return openSvg(480, 320, 480, 320)
        + """
        <defs><linearGradient id="g" x2="1" y2="1">
          <stop stop-color="#4338ca"/><stop offset="1" stop-color="#0e7490"/>
        </linearGradient></defs>
        <rect width="480" height="320" fill="url(#g)"/>
        <g fill="white" opacity=".18" transform="rotate(18 400 100)">
          <rect x="300" y="0" width="80" height="80" rx="15"/>
          <rect x="395" y="0" width="80" height="80" rx="15"/>
          <rect x="300" y="95" width="80" height="80" rx="15"/>
          <rect x="395" y="95" width="80" height="80" rx="15"/>
        </g>
        <text x="35" y="190" font-family="system-ui" font-size="72" font-weight="700" fill="white">
          Tessera<tspan x="35" dy="76">docs</tspan>
        </text></svg>
        """;
  }

  /// Wide gradient banner with a tessellated tile motif.
  private static String banner(String label, int width, int height) {
    var svg = new StringBuilder();
    svg.append(openSvg(1200, 480, width, height))
        .append("<defs><linearGradient id='g' x1='0' y1='0' x2='1' y2='1'>")
        .append("<stop offset='0' stop-color='oklch(55% 0.2 265)'/>")
        .append("<stop offset='1' stop-color='oklch(70% 0.15 200)'/>")
        .append("</linearGradient></defs><rect width='1200' height='480' fill='url(#g)'/>");
    for (var row = 0; row < 6; row++) {
      for (var col = 0; col < 15; col++) {
        var opacity = 0.04 + ((row * 7 + col * 3) % 9) * 0.02;
        svg.append("<rect x='")
            .append(col * 80 + 8)
            .append("' y='")
            .append(row * 80 + 8)
            .append("' width='64' height='64' rx='12' fill='white' fill-opacity='")
            .append(String.format(Locale.ROOT, "%.2f", opacity))
            .append("'/>");
      }
    }
    svg.append("<text x='64' y='400' font-family='system-ui' font-size='72' font-weight='700' ")
        .append("fill='white'>")
        .append(label)
        .append("</text></svg>");
    return svg.toString();
  }
}
