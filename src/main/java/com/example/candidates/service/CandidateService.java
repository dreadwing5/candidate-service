package com.example.candidates.service;

import static com.example.candidates.repository.CandidateSpecifications.experienceAtLeast;
import static com.example.candidates.repository.CandidateSpecifications.experienceAtMost;
import static com.example.candidates.repository.CandidateSpecifications.hasAllSkills;
import static com.example.candidates.repository.CandidateSpecifications.hasSource;
import static com.example.candidates.repository.CandidateSpecifications.hasStatusIn;
import static com.example.candidates.repository.CandidateSpecifications.inCity;
import static com.example.candidates.repository.CandidateSpecifications.inCountry;
import static com.example.candidates.repository.CandidateSpecifications.matchesText;
import static com.example.candidates.repository.CandidateSpecifications.noticePeriodAtMost;

import com.example.candidates.api.CandidateMapper;
import com.example.candidates.api.CandidatePatchRequest;
import com.example.candidates.api.CandidateRequest;
import com.example.candidates.api.CandidateResponse;
import com.example.candidates.api.CandidateSearchCriteria;
import com.example.candidates.api.PageResponse;
import com.example.candidates.domain.Candidate;
import com.example.candidates.repository.CandidateRepository;
import java.time.Clock;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Business rules for candidates. Returns API records rather than entities so that all lazy loading
 * happens inside the transaction.
 */
@Service
public class CandidateService {

    private static final Logger log = LoggerFactory.getLogger(CandidateService.class);

    /** Only these fields can be sorted on; each has an index or is cheap to sort. */
    static final Set<String> SORTABLE_FIELDS =
            Set.of("createdAt", "updatedAt", "lastName", "yearsOfExperience", "noticePeriodDays");

    private static final int MAX_SEARCH_TERMS = 5;

    private final CandidateRepository repository;
    private final Clock clock;

    public CandidateService(CandidateRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Transactional
    public CandidateResponse create(CandidateRequest request) {
        Candidate candidate = new Candidate();
        CandidateMapper.apply(request, candidate);
        if (repository.existsByEmail(candidate.getEmail())) {
            throw new DuplicateEmailException();
        }
        Candidate saved = saveAndFlush(candidate);
        log.info("Created candidate id={}", saved.getId());
        return CandidateMapper.toResponse(saved);
    }

    @Transactional(readOnly = true)
    public CandidateResponse get(UUID id) {
        return CandidateMapper.toResponse(load(id));
    }

    /**
     * Full replace. {@code expectedVersion} is the version the client last read (sent as If-Match);
     * if someone else has changed the candidate since, the update is rejected instead of silently
     * overwriting their change.
     */
    @Transactional
    public CandidateResponse update(UUID id, long expectedVersion, CandidateRequest request) {
        Candidate candidate = loadForWrite(id, expectedVersion, request.email());
        CandidateMapper.apply(request, candidate);
        return saveUpdate(candidate);
    }

    /** Partial update: same version and email rules as {@link #update}, but only given fields change. */
    @Transactional
    public CandidateResponse patch(UUID id, long expectedVersion, CandidatePatchRequest patch) {
        Candidate candidate = loadForWrite(id, expectedVersion, patch.email());
        CandidateMapper.applyPatch(patch, candidate);
        return saveUpdate(candidate);
    }

    /** Soft delete: the row stays for audit purposes but disappears from every read. */
    @Transactional
    public void delete(UUID id) {
        Candidate candidate = load(id);
        candidate.markDeleted(clock.instant());
        log.info("Deleted candidate id={}", id);
    }

    @Transactional(readOnly = true)
    public PageResponse<CandidateResponse> search(CandidateSearchCriteria criteria, Pageable pageable) {
        Specification<Candidate> spec = allOf(
                matchesText(searchTerms(criteria.q())),
                hasStatusIn(criteria.status()),
                hasSource(criteria.source()),
                hasAllSkills(normalizedSkills(criteria.skills())),
                inCity(criteria.city()),
                inCountry(criteria.country()),
                experienceAtLeast(criteria.minExperience()),
                experienceAtMost(criteria.maxExperience()),
                noticePeriodAtMost(criteria.maxNoticePeriodDays()));

        return PageResponse.from(
                repository.findAll(spec, withStableSort(pageable)).map(CandidateMapper::toResponse));
    }

    private Candidate load(UUID id) {
        return repository.findById(id).orElseThrow(() -> new CandidateNotFoundException(id));
    }

    /**
     * Loads a candidate for modification, checking that the client edited the latest version and
     * that a changed email (null = not changing it) isn't used by another candidate.
     */
    private Candidate loadForWrite(UUID id, long expectedVersion, String requestedEmail) {
        Candidate candidate = load(id);
        if (candidate.getVersion() != expectedVersion) {
            throw new VersionMismatchException();
        }
        String newEmail = Candidate.normalizeEmail(requestedEmail);
        if (newEmail != null && !newEmail.equals(candidate.getEmail())
                && repository.existsByEmailAndIdNot(newEmail, id)) {
            throw new DuplicateEmailException();
        }
        return candidate;
    }

    private CandidateResponse saveUpdate(Candidate candidate) {
        Candidate saved = saveAndFlush(candidate);
        log.info("Updated candidate id={} version={}", saved.getId(), saved.getVersion());
        return CandidateMapper.toResponse(saved);
    }

    /**
     * The pre-check in create/update covers the normal case; this catches the race where two
     * requests insert the same email at the same moment and the unique index rejects one.
     */
    private Candidate saveAndFlush(Candidate candidate) {
        try {
            return repository.saveAndFlush(candidate);
        } catch (DataIntegrityViolationException e) {
            throw new DuplicateEmailException();
        }
    }

    /**
     * Rejects unknown sort fields (which would otherwise fail deep inside JPA with a 500) and
     * appends the id as a tie-breaker so that paging is deterministic when sort values are equal.
     */
    private static Pageable withStableSort(Pageable pageable) {
        for (Sort.Order order : pageable.getSort()) {
            if (!SORTABLE_FIELDS.contains(order.getProperty())) {
                throw new InvalidRequestException("Cannot sort by '" + order.getProperty()
                        + "'. Allowed: " + SORTABLE_FIELDS.stream().sorted().toList());
            }
        }
        Sort sort = pageable.getSort().isSorted()
                ? pageable.getSort()
                : Sort.by(Sort.Direction.DESC, "createdAt");
        return PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), sort.and(Sort.by("id")));
    }

    private static List<String> searchTerms(String q) {
        if (q == null || q.isBlank()) {
            return List.of();
        }
        List<String> terms = Arrays.stream(q.trim().split("\\s+")).distinct().toList();
        if (terms.size() > MAX_SEARCH_TERMS) {
            throw new InvalidRequestException("Search text may contain at most " + MAX_SEARCH_TERMS + " words");
        }
        return terms;
    }

    private static List<String> normalizedSkills(List<String> skills) {
        if (skills == null) {
            return List.of();
        }
        return skills.stream()
                .filter(s -> s != null && !s.isBlank())
                .map(Candidate::normalizeSkill)
                .distinct()
                .toList();
    }

    @SafeVarargs
    private static Specification<Candidate> allOf(Specification<Candidate>... specs) {
        Specification<Candidate> matchAll = (root, query, cb) -> cb.conjunction();
        return Stream.of(specs).filter(Objects::nonNull).reduce(matchAll, Specification::and);
    }
}
