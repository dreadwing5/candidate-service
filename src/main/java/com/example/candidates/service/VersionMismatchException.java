package com.example.candidates.service;

/** The client tried to update a stale copy of a candidate (lost-update protection). */
public class VersionMismatchException extends RuntimeException {

    public VersionMismatchException() {
        super("The candidate was modified by someone else. Fetch it again and retry.");
    }
}
