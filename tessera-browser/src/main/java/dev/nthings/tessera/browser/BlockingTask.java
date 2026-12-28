package dev.nthings.tessera.browser;

/// Work for a thread of its own, from [BrowserServices#thread(BlockingTask)].
@FunctionalInterface
public interface BlockingTask {

  /// Does the work. An interruption asks it to stop, because it was cancelled or its owner is gone.
  void run() throws InterruptedException;
}
