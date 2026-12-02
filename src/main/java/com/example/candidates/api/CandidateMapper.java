package com.example.candidates.api;

import com.example.candidates.domain.Candidate;

/**
 * Hand-written mapping between API records and the entity. Small enough that a mapping library
 * would add more indirection than it saves.
 */
public final class CandidateMapper {

    private CandidateMapper() {}

    /** Copies every request field onto the entity (full-replace semantics). */
    public static void apply(CandidateRequest request, Candidate candidate) {
        candidate.setFirstName(request.firstName().trim());
        candidate.setLastName(request.lastName().trim());
        candidate.setEmail(request.email());
        candidate.setPhone(blankToNull(request.phone()));
        candidate.setCurrentTitle(blankToNull(request.currentTitle()));
        candidate.setCurrentCompany(blankToNull(request.currentCompany()));
        candidate.setCity(blankToNull(request.city()));
        candidate.setCountry(blankToNull(request.country()));
        candidate.setYearsOfExperience(request.yearsOfExperience());
        candidate.setNoticePeriodDays(request.noticePeriodDays());
        candidate.setStatus(request.status());
        candidate.setSource(request.source());
        candidate.setSkills(request.skills());
    }

    /** Copies only the fields present in the patch; everything else is left as it is. */
    public static void applyPatch(CandidatePatchRequest patch, Candidate candidate) {
        if (patch.firstName() != null) candidate.setFirstName(patch.firstName().trim());
        if (patch.lastName() != null) candidate.setLastName(patch.lastName().trim());
        if (patch.email() != null) candidate.setEmail(patch.email());
        if (patch.phone() != null) candidate.setPhone(patch.phone().trim());
        if (patch.currentTitle() != null) candidate.setCurrentTitle(blankToNull(patch.currentTitle()));
        if (patch.currentCompany() != null) candidate.setCurrentCompany(blankToNull(patch.currentCompany()));
        if (patch.city() != null) candidate.setCity(blankToNull(patch.city()));
        if (patch.country() != null) candidate.setCountry(blankToNull(patch.country()));
        if (patch.yearsOfExperience() != null) candidate.setYearsOfExperience(patch.yearsOfExperience());
        if (patch.noticePeriodDays() != null) candidate.setNoticePeriodDays(patch.noticePeriodDays());
        if (patch.status() != null) candidate.setStatus(patch.status());
        if (patch.source() != null) candidate.setSource(patch.source());
        if (patch.skills() != null) candidate.setSkills(patch.skills());
    }

    public static CandidateResponse toResponse(Candidate c) {
        return new CandidateResponse(
                c.getId(),
                c.getFirstName(),
                c.getLastName(),
                c.getEmail(),
                c.getPhone(),
                c.getCurrentTitle(),
                c.getCurrentCompany(),
                c.getCity(),
                c.getCountry(),
                c.getYearsOfExperience(),
                c.getNoticePeriodDays(),
                c.getStatus(),
                c.getSource(),
                c.getSkills().stream().sorted().toList(),
                c.getVersion(),
                c.getCreatedAt(),
                c.getUpdatedAt());
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
