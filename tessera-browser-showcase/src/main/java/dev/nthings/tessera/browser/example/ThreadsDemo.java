package dev.nthings.tessera.browser.example;

import dev.nthings.tessera.browser.BrowserRoot;
import dev.nthings.tessera.browser.Cancellable;
import dev.nthings.tessera.browser.LiveContent;
import dev.nthings.tessera.browser.LiveContext;
import dev.nthings.tessera.browser.LiveElement;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.Role;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;

/// Java threads that wait while the page goes on: a task that sleeps, threads that meet through
/// `java.util.concurrent`, and what happens when a task fails, is cancelled, or belongs to a root
/// that closes.
final class ThreadsDemo {
  private final List<String> log = new ArrayList<>();

  /// Bounded, so that its producer waits for the consumer.
  private final ArrayBlockingQueue<Integer> queue = new ArrayBlockingQueue<>(1);

  private int clicks;
  private Cancellable sleeper = () -> {};

  private ThreadsDemo() {}

  static BrowserRoot mount(String host) {
    return BrowserRoot.mount(host, new ThreadsDemo()::view);
  }

  private LiveContent view(LiveContext context) {
    var root = context.root();
    var services = root.services();
    return LiveElement.of(
            Elements.section()
                .ariaLabel("Threads")
                .children(
                    Elements.p().role(Role.STATUS).text("Clicks: " + clicks),
                    Elements.ol()
                        .ariaLabel("Log")
                        .children(log.stream().map(Elements::li).toList())))
        .children(
            Ui.button("Click", root.update(() -> clicks++)),
            Ui.button("Count down", () -> services.thread(() -> countDown(root))),
            Ui.button("Meet", () -> services.thread(this::meet)),
            Ui.button("Sleep", () -> sleeper = services.thread(() -> sleep(root))),
            Ui.button("Wake", () -> sleeper.cancel()),
            Ui.button(
                "Fail",
                () ->
                    services.thread(() -> {
                      TimeUnit.MILLISECONDS.sleep(1);
                      throw new IllegalStateException("Simulated thread failure");
                    })),
            Ui.button("Wait on the page", this::waitOnThePage),
            Ui.button("Take on the page", this::takeOnThePage),
            Ui.button("Await on the page", this::awaitOnThePage),
            Ui.button("Close threads root", root::close));
  }

  /// Shows each step while it runs.
  private void countDown(BrowserRoot root) throws InterruptedException {
    for (var left = 3; left > 0; left--) {
      log.add("left " + left);
      root.invalidate();
      Thread.sleep(Duration.ofMillis(200));
    }
    log.add("liftoff");
  }

  private void meet() throws InterruptedException {
    var producer =
        Thread.ofVirtual()
            .name("producer")
            .start(() -> {
              try {
                for (var item = 1; item <= 3; item++) {
                  queue.put(item);
                }
                log.add(Thread.currentThread().getName() + " ends");
              } catch (InterruptedException _) {
                log.add("producer interrupted");
              }
            });
    var sum = 0;
    for (var item = 1; item <= 3; item++) {
      sum += queue.take();
    }
    producer.join();
    log.add("sum " + sum + ", producer " + producer.getState());

    var lock = new ReentrantLock();
    Thread rival;
    lock.lock();
    try {
      rival = Thread.startVirtualThread(() -> takeAfter(lock));
      TimeUnit.MILLISECONDS.sleep(10);
      log.add("rival " + rival.getState());
    } finally {
      lock.unlock();
    }
    rival.join();

    try (var pool = Executors.newFixedThreadPool(2);
        var each = Executors.newVirtualThreadPerTaskExecutor()) {
      var answer = pool.submit(() -> each.submit(() -> 6 * 7).get(1, TimeUnit.SECONDS));
      log.add("answer " + answer.get());
    } catch (ExecutionException failure) {
      log.add("failed " + failure.getCause());
    }

    var ticks = new CountDownLatch(3);
    try (var timer = Executors.newSingleThreadScheduledExecutor()) {
      timer.scheduleAtFixedRate(ticks::countDown, 5, 5, TimeUnit.MILLISECONDS);
      log.add("ticked " + ticks.await(5, TimeUnit.SECONDS));
      timer.shutdownNow();
    }
    log.add("timed out " + !new CountDownLatch(1).await(5, TimeUnit.MILLISECONDS));
  }

  private void takeAfter(ReentrantLock lock) {
    lock.lock();
    try {
      log.add("rival has the lock");
    } finally {
      lock.unlock();
    }
  }

  private void sleep(BrowserRoot root) throws InterruptedException {
    log.add("asleep");
    root.invalidate();
    try {
      Thread.sleep(Duration.ofDays(1));
    } finally {
      // The page's console shows that a thread also ends when its root closes.
      log.add("woken");
      System.out.println("sleeper woken");
    }
  }

  private void waitOnThePage() {
    try {
      new CountDownLatch(1).await();
    } catch (InterruptedException _) {
      log.add("interrupted");
    }
  }

  /// Fails while [#queue] is empty, and leaves it usable.
  private void takeOnThePage() {
    try {
      log.add("took " + queue.take());
    } catch (InterruptedException _) {
      log.add("interrupted");
    }
  }

  /// Waits for a line in the log, and fails with the reason: the lock is still held in `finally`.
  private void awaitOnThePage() {
    var lock = new ReentrantReadWriteLock().writeLock();
    var logged = lock.newCondition();
    lock.lock();
    try {
      while (log.isEmpty()) {
        logged.await();
      }
    } catch (InterruptedException _) {
      log.add("interrupted");
    } finally {
      lock.unlock();
    }
  }
}
