package com.example.candidates.api;

import com.example.candidates.domain.CandidateSource;
import com.example.candidates.domain.CandidateStatus;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;

/**
 * Query parameters of {@code GET /api/v1/candidates}. Every parameter is optional and they are
 * combined with AND. List parameters accept "a,b" or repeated parameters.
 */
public record CandidateSearchCriteria(
        @Parameter(description = "Free text matched against name, email, title and company. "
                        + "Every word must match.")
                @Size(max = 100)
                String q,
        @Parameter(description = "Any of these statuses") List<CandidateStatus> status,
        CandidateSource source,
        @Parameter(description = "Candidate must have all of these skills")
                @Size(max = 10)
                List<@Size(max = 50) String> skills,
        @Size(max = 100) String city,
        @Size(max = 100) String country,
        @DecimalMin("0.0") BigDecimal minExperience,
        @DecimalMin("0.0") BigDecimal maxExperience,
        @Min(0) Integer maxNoticePeriodDays) {

    @Schema(hidden = true)
    @AssertTrue(message = "minExperience must not be greater than maxExperience")
    public boolean isExperienceRangeValid() {
        return minExperience == null
                || maxExperience == null
                || minExperience.compareTo(maxExperience) <= 0;
    }
}
