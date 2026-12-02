package com.example.candidates.service;

/** A request that is well-formed but violates a rule checked outside bean validation. */
public class InvalidRequestException extends RuntimeException {

    public InvalidRequestException(String message) {
        super(message);
    }
}
