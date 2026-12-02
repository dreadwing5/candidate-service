package com.example.candidates.api;

import com.example.candidates.domain.CandidateSource;
import com.example.candidates.domain.CandidateStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;

/**
 * Body of POST (create) and PUT (full replace). PUT replaces every field, so omitted optional
 * fields are cleared.
 */
public record CandidateRequest(
        @NotBlank @Size(max = 100) String firstName,
        @NotBlank @Size(max = 100) String lastName,
        @NotBlank @Email @Size(max = 254) String email,
        @Schema(example = "+91 98765 43210")
                @Pattern(regexp = "^\\+?[0-9 ()-]{7,20}$", message = "must be a valid phone number")
                String phone,
        @Size(max = 150) String currentTitle,
        @Size(max = 150) String currentCompany,
        @Size(max = 100) String city,
        @Size(max = 100) String country,
        @Schema(example = "4.5")
                @NotNull
                @DecimalMin("0.0")
                @DecimalMax("60.0")
                @Digits(integer = 2, fraction = 1)
                BigDecimal yearsOfExperience,
        @Min(0) @Max(365) Integer noticePeriodDays,
        @NotNull CandidateStatus status,
        CandidateSource source,
        @Size(max = 50) List<@NotBlank @Size(max = 50) String> skills) {}
