package dev.nthings.site.lab.search;

import module java.base;

/// What the index has for a query.
///
/// @param words what was typed, word by word
/// @param stems what was looked for: the stems of all words that the site has, each once
/// @param complete whether every result has all of `stems`, and not only some of them
/// @param hits the results, best first
record Answer(List<Word> words, List<Stem> stems, boolean complete, List<Hit> hits) {
  static final Answer NONE = new Answer(List.of(), List.of(), true, List.of());

  /// A word as typed. It has several stems when it is a Java name made of several words, and none
  /// when it is too common to look for.
  record Word(String typed, List<Stem> stems) {}

  /// A word without its ending, such as `sampl` for "sampled".
  ///
  /// @param isClose whether the site does not have it, so that `matches` are spelled almost like it
  /// @param matches the terms of the index to look for instead of it, or nothing
  record Stem(String term, boolean isClose, List<Match> matches) {}

  /// A term of the index. Finding it counts `weight` times as much as finding the word itself.
  record Match(String term, float weight) {}

  /// @param document the number of `entry` in the index
  record Hit(int document, Entry entry, float score) {}

  /// Why an entry is a result.
  ///
  /// @param title its title, and `text` the part of its text with the most of what was looked for
  /// @param reasons what adds up to its score
  record Finding(List<Piece> title, List<Piece> text, List<Reason> reasons) {}

  /// Some text. It stands for the stem number `stem`, or for none when that is negative.
  record Piece(String text, int stem) {}

  /// What one stem adds to the score of an entry.
  ///
  /// @param forms how the entry spells it
  /// @param times how often it is there
  record Reason(int stem, boolean isInTitle, List<String> forms, int times, float points) {}
}
