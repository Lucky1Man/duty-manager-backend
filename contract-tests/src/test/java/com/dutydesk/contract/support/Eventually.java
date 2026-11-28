package com.dutydesk.contract.support;

/**
 * Retries an assertion until it passes or {@link Config#EVENTUAL_TIMEOUT} runs out.
 *
 * <p>Use it only where a read depends on data owned by another bounded context (participant names on facts,
 * template names on facts). Those reads are instant in the monolith but may lag in an event-driven
 * implementation, and the contract allows that.
 */
public final class Eventually {

    private Eventually() {
    }

    public static void check(Runnable assertion) {
        long deadline = System.nanoTime() + Config.EVENTUAL_TIMEOUT.toNanos();
        while (true) {
            try {
                assertion.run();
                return;
            } catch (AssertionError e) {
                if (System.nanoTime() > deadline) {
                    throw e;
                }
                sleep();
            }
        }
    }

    private static void sleep() {
        try {
            Thread.sleep(100);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }
}
