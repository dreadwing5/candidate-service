package com.example.candidates.domain;

/** Where a candidate is in the hiring pipeline. */
public enum CandidateStatus {
    NEW,
    SCREENING,
    INTERVIEWING,
    OFFERED,
    HIRED,
    REJECTED
}
