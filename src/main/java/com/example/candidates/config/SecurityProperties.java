package com.example.candidates.config;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** The two demo accounts. Real deployments would delegate to an identity provider (see DESIGN.md). */
@Validated
@ConfigurationProperties(prefix = "app.security")
public record SecurityProperties(Account recruiter, Account viewer) {

    public record Account(@NotBlank String username, @NotBlank String password) {}
}
