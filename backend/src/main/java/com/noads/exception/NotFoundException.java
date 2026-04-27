package com.noads.exception;

/**
 * Thrown when a service can't find a requested entity. Mapped to 404 by
 * GlobalExceptionHandler. Use this instead of returning Optional.empty() up
 * the stack — controllers can stay terse.
 */
public class NotFoundException extends RuntimeException {
    public NotFoundException(String message) {
        super(message);
    }
}
