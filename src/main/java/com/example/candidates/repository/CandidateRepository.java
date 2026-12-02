package com.example.candidates.repository;

import com.example.candidates.domain.Candidate;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface CandidateRepository
        extends JpaRepository<Candidate, UUID>, JpaSpecificationExecutor<Candidate> {

    /** Callers must pass an already-normalized (lower-cased) email. */
    boolean existsByEmail(String email);

    boolean existsByEmailAndIdNot(String email, UUID id);
}
