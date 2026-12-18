package com.grape.play.wiim.monitor;

import com.grape.play.wiim.api.WiiMHttpTransport;
import java.util.function.Consumer;

/**
 * Runs a [WiiMPollEngine] on one daemon thread while started. start()/stop() are idempotent; stop() interrupts the sleep and the thread ends promptly.
 * Listener is called on the monitor thread: the UI layer must hop to the main thread. Only one in-flight request at a time by construction.
 */
public final class WiiMStatusMonitor {
    private final WiiMPollEngine engine; private final Consumer<WiiMSnapshot> listener;
    private Thread thread; private volatile boolean running;
    private final Object lock = new Object(); private boolean wake;

    public WiiMStatusMonitor(WiiMHttpTransport t, Consumer<WiiMSnapshot> listener) { this(new WiiMPollEngine(t, System::currentTimeMillis), listener); }
    public WiiMStatusMonitor(WiiMPollEngine engine, Consumer<WiiMSnapshot> listener) { this.engine = engine; this.listener = listener; }

    public synchronized void start() {
        if (running) return;
        running = true;
        thread = new Thread(() -> {
            while (running) {
                WiiMSnapshot s = engine.poll();
                try { listener.accept(s); } catch (RuntimeException ignored) { }
                try {
                    synchronized (lock) { if (!wake && running) lock.wait(engine.nextDelayMs()); wake = false; }
                } catch (InterruptedException e) { break; }
            }
        }, "wiim-monitor");
        thread.setDaemon(true); thread.start();
    }
    public synchronized void stop() {
        running = false;
        if (thread != null) { thread.interrupt(); thread = null; }
    }
    /** Polls again right away (e.g. after a control command) instead of waiting for the normal delay. */
    public void pollNow() { synchronized (lock) { wake = true; lock.notifyAll(); } }
    public boolean isRunning() { return running; }
}
