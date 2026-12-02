package com.example.candidates.repository;

import com.example.candidates.domain.Candidate;
import com.example.candidates.domain.CandidateSource;
import com.example.candidates.domain.CandidateStatus;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import org.springframework.data.jpa.domain.Specification;

/**
 * Small, composable query building blocks. Each method returns {@code null} when its filter is not
 * set; Spring Data ignores null specifications, so callers can combine all of them unconditionally.
 */
public final class CandidateSpecifications {

    private static final char LIKE_ESCAPE = '\\';

    private CandidateSpecifications() {}

    /**
     * Free-text search. The text is split on whitespace; every term must match at least one of
     * name, email, title or company. "jane acme" therefore finds Jane who works at Acme.
     */
    public static Specification<Candidate> matchesText(List<String> terms) {
        if (terms == null || terms.isEmpty()) {
            return null;
        }
        return (root, query, cb) -> {
            List<Predicate> perTerm = new ArrayList<>();
            for (String term : terms) {
                String pattern = "%" + escapeLike(term.toLowerCase(Locale.ROOT)) + "%";
                perTerm.add(cb.or(
                        likeLower(cb, root.get("firstName"), pattern),
                        likeLower(cb, root.get("lastName"), pattern),
                        cb.like(root.get("email"), pattern, LIKE_ESCAPE),
                        likeLower(cb, root.get("currentTitle"), pattern),
                        likeLower(cb, root.get("currentCompany"), pattern)));
            }
            return cb.and(perTerm.toArray(Predicate[]::new));
        };
    }

    public static Specification<Candidate> hasStatusIn(Collection<CandidateStatus> statuses) {
        if (statuses == null || statuses.isEmpty()) {
            return null;
        }
        return (root, query, cb) -> root.get("status").in(statuses);
    }

    public static Specification<Candidate> hasSource(CandidateSource source) {
        if (source == null) {
            return null;
        }
        return (root, query, cb) -> cb.equal(root.get("source"), source);
    }

    /**
     * Candidate must have <em>all</em> listed skills. One correlated EXISTS per skill, rather than
     * a join, so the main query never returns duplicate rows and paging counts stay correct.
     */
    public static Specification<Candidate> hasAllSkills(Collection<String> skills) {
        if (skills == null || skills.isEmpty()) {
            return null;
        }
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            for (String skill : skills) {
                Subquery<Integer> sub = query.subquery(Integer.class);
                Root<Candidate> correlated = sub.correlate(root);
                Join<Candidate, String> skillJoin = correlated.join("skills");
                sub.select(cb.literal(1)).where(cb.equal(skillJoin, skill));
                predicates.add(cb.exists(sub));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    public static Specification<Candidate> inCity(String city) {
        return equalsIgnoreCase("city", city);
    }

    public static Specification<Candidate> inCountry(String country) {
        return equalsIgnoreCase("country", country);
    }

    public static Specification<Candidate> experienceAtLeast(BigDecimal min) {
        if (min == null) {
            return null;
        }
        return (root, query, cb) -> cb.greaterThanOrEqualTo(root.get("yearsOfExperience"), min);
    }

    public static Specification<Candidate> experienceAtMost(BigDecimal max) {
        if (max == null) {
            return null;
        }
        return (root, query, cb) -> cb.lessThanOrEqualTo(root.get("yearsOfExperience"), max);
    }

    public static Specification<Candidate> noticePeriodAtMost(Integer days) {
        if (days == null) {
            return null;
        }
        return (root, query, cb) -> cb.lessThanOrEqualTo(root.get("noticePeriodDays"), days);
    }

    private static Specification<Candidate> equalsIgnoreCase(String attribute, String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        return (root, query, cb) -> cb.equal(cb.lower(root.get(attribute)), normalized);
    }

    private static Predicate likeLower(CriteriaBuilder cb, Expression<String> field, String pattern) {
        return cb.like(cb.lower(field), pattern, LIKE_ESCAPE);
    }

    /** Stops user input such as "%" or "_" from acting as LIKE wildcards. */
    static String escapeLike(String input) {
        return input.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
