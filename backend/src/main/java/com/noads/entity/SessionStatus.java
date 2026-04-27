package com.noads.entity;

import java.util.Set;

/**
 * Session lifecycle. Mirrors business-layer §6.1.
 *
 *   CREATED -> QUEUED -> RUNNING <-> WAITING_HIL
 *                   \-> COMPLETED / FAILED / CANCELLED
 *
 * Any non-active terminal state (or active state once cancelled) can be the
 * source of POST /clone -> new Session(CREATED).
 */
public enum SessionStatus {
    CREATED,
    QUEUED,
    RUNNING,
    WAITING_HIL,
    COMPLETED,
    FAILED,
    CANCELLED;

    private static final Set<SessionStatus> ACTIVE = Set.of(QUEUED, RUNNING, WAITING_HIL);
    private static final Set<SessionStatus> TERMINAL = Set.of(COMPLETED, FAILED, CANCELLED);

    public boolean isActive() { return ACTIVE.contains(this); }
    public boolean isTerminal() { return TERMINAL.contains(this); }
    /** Clone is allowed from anything except live work — cancel first if you must. */
    public boolean isClonable() { return this == CREATED || isTerminal(); }
}
