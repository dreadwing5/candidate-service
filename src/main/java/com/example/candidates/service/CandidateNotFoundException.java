package com.example.candidates.service;

import java.util.UUID;

public class CandidateNotFoundException extends RuntimeException {

    public CandidateNotFoundException(UUID id) {
        super("Candidate " + id + " was not found");
    }
}
