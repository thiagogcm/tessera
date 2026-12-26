package dev.nthings.site.ecosystem;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;

/// Records every call between the participants of a run, with its answer.
final class Evidence {
  /// The answer to a call, and the number under which it was recorded.
  record Observed<T>(int event, Answer<T> answer) {}

  private final List<Rehearsal.Event> events = new ArrayList<>();
  private int calls;
  private int depth;

  /// Makes the call `call` and records it. `words` tells what was given.
  <T> Observed<T> call(
      Participant from,
      Participant to,
      String asks,
      Supplier<Answer<T>> call,
      Function<T, String> words) {
    var number = ++calls;
    var inside = depth++;
    var answer = call.get();
    depth--;
    events.add(
        new Rehearsal.Event(
            number, inside > 0, from, to, asks, answer.text(words), answer.isRefused()));
    return new Observed<>(number, answer);
  }

  /// Every call, in the order they were made.
  List<Rehearsal.Event> events() {
    return events.stream().sorted(Comparator.comparingInt(Rehearsal.Event::number)).toList();
  }
}
