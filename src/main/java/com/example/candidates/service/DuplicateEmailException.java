package com.example.candidates.service;

public class DuplicateEmailException extends RuntimeException {

    public DuplicateEmailException() {
        // The email itself is deliberately left out of the message so it never reaches the logs.
        super("A candidate with this email already exists");
    }
}
