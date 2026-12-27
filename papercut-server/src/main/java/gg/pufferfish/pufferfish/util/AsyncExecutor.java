package gg.pufferfish.pufferfish.util;

import gg.pufferfish.pufferfish.PufferfishLogger;

import java.util.ArrayDeque;
import java.util.Objects;
import java.util.Queue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantLock;
import java.util.logging.Level;

/** A single-thread executor with an explicit, idempotent shutdown operation. */
public class AsyncExecutor implements Runnable {

    private final Queue<Runnable> jobs = new ArrayDeque<>();
    private final Lock mutex = new ReentrantLock();
    private final Condition cond = mutex.newCondition();
    private final Thread thread;
    private volatile boolean killswitch;
    private volatile boolean started;

    public AsyncExecutor(String threadName) {
        this.thread = new Thread(this, threadName);
        this.thread.setDaemon(true);
    }

    public synchronized void start() {
        if (this.started) {
            throw new IllegalStateException("Executor has already been started");
        }
        if (this.killswitch) {
            return;
        }
        this.started = true;
        this.thread.start();
    }

    /** Stops the worker and discards work which has not started yet. */
    public void kill() {
        this.mutex.lock();
        try {
            this.killswitch = true;
            this.jobs.clear();
            this.cond.signalAll();
        } finally {
            this.mutex.unlock();
        }
        this.thread.interrupt();
    }

    public void close() {
        this.kill();
    }

    public boolean isShutdown() {
        return this.killswitch;
    }

    public boolean awaitTermination(long timeout, TimeUnit unit) throws InterruptedException {
        Objects.requireNonNull(unit, "unit");
        if (!this.started) {
            return true;
        }
        if (timeout <= 0) {
            return !this.thread.isAlive();
        }
        long nanos = unit.toNanos(timeout);
        long millis = nanos / 1_000_000L;
        int remainingNanos = (int) (nanos % 1_000_000L);
        if (millis == 0 && remainingNanos == 0) {
            return !this.thread.isAlive();
        }
        this.thread.join(millis, remainingNanos);
        return !this.thread.isAlive();
    }

    public void submit(Runnable runnable) {
        Objects.requireNonNull(runnable, "runnable");
        this.mutex.lock();
        try {
            if (this.killswitch) {
                throw new RejectedExecutionException("Executor is shut down");
            }
            this.jobs.offer(runnable);
            this.cond.signal();
        } finally {
            this.mutex.unlock();
        }
    }

    @Override
    public void run() {
        try {
            while (true) {
                final Runnable runnable;
                try {
                    runnable = this.takeRunnable();
                } catch (InterruptedException e) {
                    // An interrupt is a shutdown request, not a reason to spin.
                    if (!this.killswitch) {
                        this.kill();
                    }
                    break;
                }
                if (runnable == null) {
                    break;
                }
                try {
                    runnable.run();
                } catch (Exception e) {
                    PufferfishLogger.LOGGER.log(Level.SEVERE, e,
                            () -> "Failed to execute async job for thread " + this.thread.getName());
                }
            }
        } finally {
            this.killswitch = true;
            this.mutex.lock();
            try {
                this.jobs.clear();
                this.cond.signalAll();
            } finally {
                this.mutex.unlock();
            }
        }
    }

    private Runnable takeRunnable() throws InterruptedException {
        this.mutex.lock();
        try {
            while (this.jobs.isEmpty() && !this.killswitch) {
                this.cond.await();
            }
            if (this.killswitch) {
                this.jobs.clear();
                return null;
            }
            return this.jobs.poll();
        } finally {
            this.mutex.unlock();
        }
    }
}
