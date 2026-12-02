package com.example.candidates.api;

import com.example.candidates.domain.CandidateSource;
import com.example.candidates.domain.CandidateStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record CandidateResponse(
        UUID id,
        String firstName,
        String lastName,
        String email,
        String phone,
        String currentTitle,
        String currentCompany,
        String city,
        String country,
        BigDecimal yearsOfExperience,
        Integer noticePeriodDays,
        CandidateStatus status,
        CandidateSource source,
        List<String> skills,
        long version,
        Instant createdAt,
        Instant updatedAt) {}
