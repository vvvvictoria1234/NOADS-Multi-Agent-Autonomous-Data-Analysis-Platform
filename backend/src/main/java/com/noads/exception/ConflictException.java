package com.noads.exception;

/** 409 — the requested operation conflicts with current state (e.g. clone a still-running session). */
public class ConflictException extends RuntimeException {
    public ConflictException(String message) {
        super(message);
    }
}
