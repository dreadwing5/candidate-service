package com.example.candidates.api;

/** PUT without If-Match: we refuse blind overwrites (HTTP 428). */
public class PreconditionRequiredException extends RuntimeException {

    public PreconditionRequiredException() {
        super("Updates require an If-Match header containing the candidate's ETag");
    }
}
