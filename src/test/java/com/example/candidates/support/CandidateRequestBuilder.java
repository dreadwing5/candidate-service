package com.example.candidates.support;

import com.example.candidates.api.CandidateRequest;
import com.example.candidates.domain.CandidateSource;
import com.example.candidates.domain.CandidateStatus;
import java.math.BigDecimal;
import java.util.List;

/** Valid-by-default request builder; tests change only the fields they care about. */
public final class CandidateRequestBuilder {

    private String firstName = "Jane";
    private String lastName = "Doe";
    private String email = "jane.doe@example.com";
    private String phone = "+91 98765 43210";
    private String currentTitle = "Backend Engineer";
    private String currentCompany = "Acme";
    private String city = "Bengaluru";
    private String country = "India";
    private BigDecimal yearsOfExperience = new BigDecimal("4.5");
    private Integer noticePeriodDays = 30;
    private CandidateStatus status = CandidateStatus.NEW;
    private CandidateSource source = CandidateSource.LINKEDIN;
    private List<String> skills = List.of("Java", "Spring");

    public static CandidateRequestBuilder aCandidate() {
        return new CandidateRequestBuilder();
    }

    public CandidateRequestBuilder name(String firstName, String lastName) {
        this.firstName = firstName;
        this.lastName = lastName;
        return this;
    }

    public CandidateRequestBuilder email(String email) {
        this.email = email;
        return this;
    }

    public CandidateRequestBuilder phone(String phone) {
        this.phone = phone;
        return this;
    }

    public CandidateRequestBuilder title(String title, String company) {
        this.currentTitle = title;
        this.currentCompany = company;
        return this;
    }

    public CandidateRequestBuilder location(String city, String country) {
        this.city = city;
        this.country = country;
        return this;
    }

    public CandidateRequestBuilder experience(String years) {
        this.yearsOfExperience = years == null ? null : new BigDecimal(years);
        return this;
    }

    public CandidateRequestBuilder noticePeriodDays(Integer days) {
        this.noticePeriodDays = days;
        return this;
    }

    public CandidateRequestBuilder status(CandidateStatus status) {
        this.status = status;
        return this;
    }

    public CandidateRequestBuilder source(CandidateSource source) {
        this.source = source;
        return this;
    }

    public CandidateRequestBuilder skills(String... skills) {
        this.skills = List.of(skills);
        return this;
    }

    public CandidateRequest build() {
        return new CandidateRequest(firstName, lastName, email, phone, currentTitle, currentCompany, city,
                country, yearsOfExperience, noticePeriodDays, status, source, skills);
    }
}
