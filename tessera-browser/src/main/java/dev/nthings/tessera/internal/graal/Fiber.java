package dev.nthings.tessera.internal.graal;

import java.lang.Thread.State;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;
import org.graalvm.webimage.api.JS;
import org.graalvm.webimage.api.JSObject;
import org.jspecify.annotations.Nullable;

/// The execution of one started thread, on a WebAssembly stack that the browser suspends while the
/// thread waits.
///
/// The browser runs one stack at a time and changes stacks only where a thread waits or ends, so
/// the code between two waits is never interleaved with other Java code. The page's own thread,
/// which runs event handlers and renders, has JavaScript below it on its stack and cannot wait.
final class Fiber {
  /// The page's own thread. Only it can initialize this class, as it starts every other one.
  private static final Thread PAGE = Thread.currentThread();

  private static final double FOREVER = -1;

  private final Thread thread;
  private final Runnable onExit;
  private final List<Thread> joining = new ArrayList<>();
  private State state = State.RUNNABLE;

  /// Whether the next wait ends at once.
  private boolean permit;

  /// What [#wake()] resumes, while the thread waits.
  private @Nullable JSObject waiter;

  private Fiber(Thread thread, Runnable onExit) {
    this.thread = thread;
    this.onExit = onExit;
  }

  /// Runs `thread` on a stack of its own once the current task ends, and `onExit` after it.
  static void start(Thread thread, Runnable onExit) {
    if (of(thread) != null) {
      throw new IllegalThreadStateException("The thread was already started");
    }
    var fiber = new Fiber(thread, onExit);
    target(thread).fiber = fiber;
    launchStack(fiber::run);
  }

  /// The execution of `thread`, or `null` for a thread that has not started and for the page's own.
  static @Nullable Fiber of(Thread thread) {
    return target(thread).fiber;
  }

  private static ThreadTarget target(Thread thread) {
    return (ThreadTarget) (Object) thread;
  }

  State state() {
    return state;
  }

  private void run() {
    mount(thread);
    try {
      thread.run();
    } catch (Throwable failure) {
      var handler = thread.getUncaughtExceptionHandler();
      if (handler != null) {
        handler.uncaughtException(thread, failure);
      }
    } finally {
      state = State.TERMINATED;
      onExit.run();
      joining.forEach(LockSupport::unpark);
      joining.clear();
      mount(PAGE);
    }
  }

  // --- Waiting ------------------------------------------------------------------------------

  /// Suspends the current thread until it is unparked or interrupted. It may also return for no
  /// reason, as [LockSupport#park()] may.
  static void park() {
    current().suspend(State.WAITING, FOREVER);
  }

  /// [#park()] for at most `nanos`.
  static void parkNanos(long nanos) {
    if (nanos > 0) {
      // A timer takes an int, and a wait may end early.
      var millis = Math.min(nanos / 1e6, Integer.MAX_VALUE);
      current().suspend(State.TIMED_WAITING, millis);
    }
  }

  static void unpark(@Nullable Thread thread) {
    var fiber = thread == null ? null : of(thread);
    if (fiber != null) {
      fiber.permit = true;
      fiber.wake();
    }
  }

  static void sleep(long nanos) throws InterruptedException {
    var end = System.nanoTime() + nanos;
    while (true) {
      if (Thread.interrupted()) {
        throw new InterruptedException();
      }
      var left = end - System.nanoTime();
      if (left <= 0) {
        return;
      }
      parkNanos(left);
    }
  }

  /// Waits until `thread` ends, for at most `nanos`.
  ///
  /// @return whether it has ended
  static boolean join(Thread thread, long nanos) throws InterruptedException {
    var fiber = of(thread);
    if (fiber == null) {
      return false;
    }
    var end = System.nanoTime() + nanos;
    while (fiber.state != State.TERMINATED) {
      if (Thread.interrupted()) {
        throw new InterruptedException();
      }
      var left = end - System.nanoTime();
      if (left <= 0) {
        return false;
      }
      fiber.joining.add(Thread.currentThread());
      parkNanos(left);
      fiber.joining.remove(Thread.currentThread());
    }
    return true;
  }

  /// Milliseconds as nanoseconds, where zero stands for no limit, as in [Thread#join(long)].
  static long limit(long millis) {
    return millis == 0 ? Long.MAX_VALUE / 2 : TimeUnit.MILLISECONDS.toNanos(millis);
  }

  /// Rejects the page's own thread, which cannot wait.
  static void requireWait() {
    current();
  }

  void wake() {
    if (waiter != null) {
      wakeStack(waiter);
    }
  }

  private static Fiber current() {
    var fiber = of(Thread.currentThread());
    if (fiber == null) {
      throw new IllegalStateException(
          "The page's own thread cannot wait, because the page would freeze. Wait in a thread, from"
              + " BrowserServices.thread(...) or Thread.ofVirtual().");
    }
    return fiber;
  }

  private void suspend(State waiting, double millis) {
    if (!permit && !thread.isInterrupted()) {
      var token = JSObject.create();
      waiter = token;
      state = waiting;
      mount(PAGE);
      suspendStack(token, millis);
      mount(thread);
      state = State.RUNNABLE;
      waiter = null;
    }
    permit = false;
  }

  /// Makes `next` the current thread. The page's own thread carries every other one.
  private static void mount(Thread next) {
    CurrentThreadTarget.setCurrentThread(PAGE, next);
  }

  // --- WebAssembly stacks -------------------------------------------------------------------

  /// Calls `body` on a new stack, in a task of its own. The names in the script belong to the
  /// launcher of the pinned Web Image toolchain, which has no other way to reach the function that
  /// implements a Java method.
  @JS(
      args = {"body"},
      value =
          """
          if (!WebAssembly.promising) {
            throw new Error("Java threads require WebAssembly JavaScript Promise Integration.");
          }
          const java = conversion.unproxy(body);
          const handler = conversion.getOrCreateProxyHandler(conversion.getHub(java));
          const run = WebAssembly.promising(handler._getSingleAbstractMethod(body).method);
          scheduler.postTask(() => run(java)).catch(reportError);
          """)
  private static native void launchStack(Runnable body);

  /// Suspends the current stack until [#wakeStack(JSObject)] or, unless negative, for `millis`. The
  /// compiler's import adapter makes this function a suspending one, by its name.
  @JS.Coerce
  @JS(
      args = {"waiter", "millis"},
      value =
          """
          return new Promise(resume => {
            const timer = millis < 0 ? undefined : setTimeout(resume, millis);
            waiter.wake = () => {
              clearTimeout(timer);
              scheduler.postTask(resume);
            };
          });
          """)
  private static native void suspendStack(JSObject waiter, double millis);

  @JS(
      args = {"waiter"},
      value = "waiter.wake();")
  private static native void wakeStack(JSObject waiter);
}
