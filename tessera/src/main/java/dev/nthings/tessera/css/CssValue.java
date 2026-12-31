package dev.nthings.tessera.css;

/// A typed CSS value that serializes into a declaration.
///
/// Style methods accept only the value category their property takes, so a color cannot be passed
/// where a length belongs. Keyword sets are enums ([CssKeyword]); compounds are records.
public sealed interface CssValue
    permits CssLength,
        OpenType,
        CssColor,
        CssNumber,
        CssDuration,
        Easing,
        CssShadow,
        Border,
        Background,
        ImageLayer,
        GridTracks,
        GridAreas,
        GridPlacement,
        Transform,
        Translation,
        CssFilter,
        CssImage,
        CssImage.Stop,
        CssImage.AngularStop,
        CssShape,
        CssShape.Point,
        FontStack,
        CssContent,
        ScrollTimeline,
        Anchor,
        Counter,
        CustomProperty,
        DesignToken,
        PositionArea,
        PositionTry,
        GridTrack,
        CssKeyword {

  /// The value as it appears after the property name in a declaration.
  String toCss();
}
