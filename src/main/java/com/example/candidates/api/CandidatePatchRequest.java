package com.example.candidates.api;

import com.example.candidates.domain.CandidateSource;
import com.example.candidates.domain.CandidateStatus;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;

/**
 * Body of PATCH: only the fields present are changed, so a status change is just
 * {@code {"status": "INTERVIEWING"}}.
 *
 * <p>A missing or null field means "leave unchanged", so PATCH cannot clear an optional field;
 * use PUT for that. This is simpler than full JSON Merge Patch (RFC 7396), where null means
 * "remove", and covers the common case of partial edits.
 *
 * <p>The rules match {@link CandidateRequest}. {@code @NotBlank} etc. are only checked when the
 * field is present, because Bean Validation skips null values for those constraints.
 */
public record CandidatePatchRequest(
        @Size(min = 1, max = 100) @Pattern(regexp = ".*\\S.*", message = "must not be blank") String firstName,
        @Size(min = 1, max = 100) @Pattern(regexp = ".*\\S.*", message = "must not be blank") String lastName,
        @Email @Size(max = 254) @Pattern(regexp = ".*\\S.*", message = "must not be blank") String email,
        @Pattern(regexp = "^\\+?[0-9 ()-]{7,20}$", message = "must be a valid phone number") String phone,
        @Size(max = 150) String currentTitle,
        @Size(max = 150) String currentCompany,
        @Size(max = 100) String city,
        @Size(max = 100) String country,
        @DecimalMin("0.0") @DecimalMax("60.0") @Digits(integer = 2, fraction = 1) BigDecimal yearsOfExperience,
        @Min(0) @Max(365) Integer noticePeriodDays,
        CandidateStatus status,
        CandidateSource source,
        @Size(max = 50) List<@NotBlank @Size(max = 50) String> skills) {}
