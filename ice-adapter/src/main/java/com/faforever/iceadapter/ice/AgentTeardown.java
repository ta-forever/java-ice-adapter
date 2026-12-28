package com.faforever.iceadapter.ice;

import lombok.extern.slf4j.Slf4j;
import org.ice4j.ice.Agent;

import java.util.Arrays;
import java.util.stream.Collectors;

/**
 * Frees ICE agents on a thread of their own.
 *
 * Agent.free() closes sockets and waits for their readers, and on rare occasions never returns (observed 2026-12-28).
 * Called directly, that blocked the RPC thread while it held the lock on the peers of the game session: the adapter
 * ignored every further command, including quit, could not close its other peers, and kept sending offers to the players
 * of a finished game. This way a hanging teardown only costs the resources of that one agent.
 */
@Slf4j
final class AgentTeardown {

    static final long HANG_WARNING_MILLIS = 10_000;

    private AgentTeardown() {
    }

    static void free(Agent agent, String logPrefix) {
        Thread freeThread = new Thread(() -> {
            try {
                agent.free();
            } catch (RuntimeException e) {
                log.error(logPrefix + "Error while freeing ICE agent", e);
            }
        }, "free-agent");
        freeThread.setDaemon(true);
        freeThread.start();

        Thread watchThread = new Thread(() -> {
            try {
                freeThread.join(HANG_WARNING_MILLIS);
            } catch (InterruptedException e) {
                return;
            }
            StackTraceElement[] stackTrace = freeThread.getStackTrace();
            if (freeThread.isAlive()) {
                log.error(logPrefix + "Freeing the ICE agent hangs since {} ms at:\n{}\nother ice4j threads:\n{}", HANG_WARNING_MILLIS,
                        format(stackTrace), otherIceThreads(freeThread));
            }
        }, "free-agent-watch");
        watchThread.setDaemon(true);
        watchThread.start();
    }

    /** The thread that is being waited for is most likely one of these */
    private static String otherIceThreads(Thread freeThread) {
        return Thread.getAllStackTraces().entrySet().stream()
                .filter(entry -> entry.getKey() != freeThread)
                .filter(entry -> Arrays.stream(entry.getValue()).anyMatch(element -> element.getClassName().startsWith("org.ice4j.")))
                .map(entry -> entry.getKey().getName() + " " + entry.getKey().getState() + "\n" + format(entry.getValue()))
                .collect(Collectors.joining("\n"));
    }

    private static String format(StackTraceElement[] stackTrace) {
        return Arrays.stream(stackTrace).map(element -> "\tat " + element).collect(Collectors.joining("\n"));
    }
}
