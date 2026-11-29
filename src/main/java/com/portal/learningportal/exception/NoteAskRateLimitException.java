package com.portal.learningportal.exception;

public class NoteAskRateLimitException extends RuntimeException {

    public NoteAskRateLimitException(String message) {
        super(message);
    }
}