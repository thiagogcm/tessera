package dev.nthings.tessera.internal.mount;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Random;
import java.util.function.Function;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/// Sibling matching and minimal movement, checked against independent oracles on seeded random
/// sibling lists and on a model of the DOM operations the reconciler performs with a plan.
@DisplayName("Sibling plan")
class SiblingPlanTest {
  private static final int SEEDS = 4_000;

  /// Unkeyed identities: tag names, text and group definitions shared by several siblings.
  private static final List<String> KINDS = List.of("div", "span", "#text", "Field");

  @Test
  @DisplayName("edited lists keep each surviving node and avoid unnecessary moves")
  void reordersPreserveExistingNodes() {
    for (var seed = 0; seed < SEEDS; seed++) {
      var random = new Random(seed);
      var previous = siblings(random, List.of());
      var next = siblings(random, previous);
      var plan = plan(previous, next);
      var message = "seed " + seed + ": " + previous + " -> " + next;
      // Give each old identity a queue. Reading the requested list consumes the next
      // available node for that identity, independently of the implementation's matches.
      var available = new HashMap<String, ArrayDeque<Integer>>();
      for (int i = 0; i < previous.size(); i++) {
        available.computeIfAbsent(previous.get(i), _ -> new ArrayDeque<>()).add(i);
      }
      var wanted = new ArrayList<String>();
      var retained = new ArrayList<Integer>();
      for (int i = 0; i < next.size(); i++) {
        var nodes = available.get(next.get(i));
        if (nodes == null || nodes.isEmpty()) {
          wanted.add("n" + i);
        } else {
          int index = nodes.removeFirst();
          wanted.add("p" + index);
          retained.add(index);
        }
      }
      assertThat(apply(previous, next, plan)).as(message).isEqualTo(wanted);
      assertThat(moves(plan, next.size()))
          .as(message)
          .isEqualTo(retained.size() - longestIncreasingRun(retained));
    }
  }

  private static SiblingPlan plan(List<String> previous, List<String> next) {
    return SiblingPlan.of(previous, Function.identity(), next, Function.identity());
  }

  private static int moves(SiblingPlan plan, int nextSize) {
    var moves = 0;
    for (var index = 0; index < nextSize; index++) {
      if (plan.moves(index)) {
        moves++;
      }
    }
    return moves;
  }

  /// Up to 12 siblings with unique keys and repeated unkeyed kinds. With `previous` children, the
  /// list derives from them as a render would: keyed children are dropped, reordered and joined by
  /// new keys, and unkeyed kinds come and go.
  private static List<String> siblings(Random random, List<String> previous) {
    var children = new ArrayList<String>();
    if (previous.isEmpty() || random.nextInt(10) == 0) {
      var size = random.nextInt(13);
      for (var index = 0; index < size; index++) {
        children.add(random.nextBoolean() ? "key:" + index : kind(random));
      }
      return children;
    }
    for (var child : previous) {
      if (random.nextInt(5) != 0) {
        children.add(child);
      }
    }
    switch (random.nextInt(4)) {
      case 0 -> Collections.shuffle(children, random);
      case 1 -> Collections.reverse(children);
      case 2 -> {
        if (children.size() > 1) {
          children.add(
              random.nextInt(children.size()), children.remove(random.nextInt(children.size())));
        }
      }
      default -> {}
    }
    var additions = random.nextInt(4);
    for (var index = 0; index < additions && children.size() < 12; index++) {
      var child = random.nextBoolean() ? "key:new" + index : kind(random);
      children.add(random.nextInt(children.size() + 1), child);
    }
    return children;
  }

  private static String kind(Random random) {
    return KINDS.get(random.nextInt(KINDS.size()));
  }

  /// The length of the longest strictly increasing subsequence of `values`, by quadratic search.
  private static int longestIncreasingRun(List<Integer> values) {
    var lengths = new int[values.size()];
    var longest = 0;
    for (var index = 0; index < values.size(); index++) {
      lengths[index] = 1;
      for (var before = 0; before < index; before++) {
        if (values.get(before) < values.get(index)) {
          lengths[index] = Math.max(lengths[index], lengths[before] + 1);
        }
      }
      longest = Math.max(longest, lengths[index]);
    }
    return longest;
  }

  /// Performs a plan's DOM operations, in the reconciler's order, on a list of previous nodes
  /// followed by an end marker, then checks that nothing retained in place ever moved.
  private static List<String> apply(List<String> previous, List<String> next, SiblingPlan plan) {
    var dom = new LinkedList<String>();
    for (var slot = 0; slot < previous.size(); slot++) {
      dom.add("p" + slot);
    }
    dom.add("end");
    var stable = new ArrayList<String>(dom);
    for (var index = next.size() - 1; index >= 0; index--) {
      if (plan.moves(index)) {
        var node = "p" + plan.match(index);
        dom.remove(node);
        dom.add(dom.indexOf(anchor(plan, index)), node);
        stable.remove(node);
      }
    }
    for (var index = 0; index < next.size(); index++) {
      if (plan.match(index) == SiblingPlan.NEW) {
        dom.add(dom.indexOf(anchor(plan, index)), "n" + index);
      }
    }
    for (var slot = 0; slot < previous.size(); slot++) {
      if (!plan.retains(slot)) {
        dom.remove("p" + slot);
        stable.remove("p" + slot);
      }
    }
    // Children that did not move keep their previous relative order.
    assertThat(dom).containsSubsequence(stable);
    assertThat(dom.removeLast()).isEqualTo("end");
    return dom;
  }

  /// The node next child `index` is placed before.
  private static String anchor(SiblingPlan plan, int index) {
    var slot = plan.anchor(index);
    return slot == SiblingPlan.END ? "end" : "p" + slot;
  }
}
