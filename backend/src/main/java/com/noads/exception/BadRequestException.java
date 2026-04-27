package com.noads.exception;

/** 400 — caller's input is malformed in a way validation annotations can't catch. */
public class BadRequestException extends RuntimeException {
    public BadRequestException(String message) {
        super(message);
    }
}
