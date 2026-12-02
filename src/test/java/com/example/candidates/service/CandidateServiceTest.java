package com.example.candidates.service;

import static com.example.candidates.support.CandidateRequestBuilder.aCandidate;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.candidates.api.CandidateResponse;
import com.example.candidates.api.CandidateSearchCriteria;
import com.example.candidates.domain.Candidate;
import com.example.candidates.repository.CandidateRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class CandidateServiceTest {

    private static final Instant NOW = Instant.parse("2026-01-15T10:00:00Z");
    private static final CandidateSearchCriteria NO_FILTERS =
            new CandidateSearchCriteria(null, null, null, null, null, null, null, null, null);

    @Mock
    private CandidateRepository repository;

    private CandidateService service;

    @BeforeEach
    void setUp() {
        service = new CandidateService(repository, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void createNormalizesEmailAndSkills() {
        when(repository.existsByEmail("jane.doe@example.com")).thenReturn(false);
        when(repository.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));

        CandidateResponse response = service.create(
                aCandidate().email("  Jane.Doe@Example.COM ").skills("Java", " java ", "Spring Boot").build());

        assertThat(response.email()).isEqualTo("jane.doe@example.com");
        assertThat(response.skills()).containsExactly("java", "spring boot");
    }

    @Test
    void createRejectsDuplicateEmailWithoutSaving() {
        when(repository.existsByEmail("jane.doe@example.com")).thenReturn(true);

        assertThatThrownBy(() -> service.create(aCandidate().build())).isInstanceOf(DuplicateEmailException.class);
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void createTranslatesUniqueIndexRaceIntoDuplicateEmail() {
        when(repository.existsByEmail(any())).thenReturn(false);
        when(repository.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("ux_candidates_email_active"));

        assertThatThrownBy(() -> service.create(aCandidate().build())).isInstanceOf(DuplicateEmailException.class);
    }

    @Test
    void getUnknownIdThrowsNotFound() {
        UUID id = UUID.randomUUID();
        when(repository.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.get(id))
                .isInstanceOf(CandidateNotFoundException.class)
                .hasMessageContaining(id.toString());
    }

    @Test
    void updateWithStaleVersionIsRejected() {
        UUID id = UUID.randomUUID();
        when(repository.findById(id)).thenReturn(Optional.of(existingCandidate(3)));

        assertThatThrownBy(() -> service.update(id, 2, aCandidate().build()))
                .isInstanceOf(VersionMismatchException.class);
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void updateToAnotherCandidatesEmailIsRejected() {
        UUID id = UUID.randomUUID();
        when(repository.findById(id)).thenReturn(Optional.of(existingCandidate(0)));
        when(repository.existsByEmailAndIdNot("taken@example.com", id)).thenReturn(true);

        assertThatThrownBy(() -> service.update(id, 0, aCandidate().email("taken@example.com").build()))
                .isInstanceOf(DuplicateEmailException.class);
    }

    @Test
    void updateKeepingOwnEmailSkipsUniquenessCheck() {
        UUID id = UUID.randomUUID();
        when(repository.findById(id)).thenReturn(Optional.of(existingCandidate(0)));
        when(repository.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));

        CandidateResponse response = service.update(id, 0, aCandidate().title("Staff Engineer", "Acme").build());

        assertThat(response.currentTitle()).isEqualTo("Staff Engineer");
        verify(repository, never()).existsByEmailAndIdNot(any(), any());
    }

    @Test
    void patchChangesOnlyProvidedFieldsAndSkipsEmailCheckWhenEmailAbsent() {
        UUID id = UUID.randomUUID();
        when(repository.findById(id)).thenReturn(Optional.of(existingCandidate(0)));
        when(repository.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));
        var patch = new com.example.candidates.api.CandidatePatchRequest(null, null, null, null, null, null, null,
                null, null, null, com.example.candidates.domain.CandidateStatus.HIRED, null, null);

        CandidateResponse response = service.patch(id, 0, patch);

        assertThat(response.status()).isEqualTo(com.example.candidates.domain.CandidateStatus.HIRED);
        assertThat(response.firstName()).isEqualTo("Jane");
        assertThat(response.skills()).containsExactly("java", "spring");
        verify(repository, never()).existsByEmailAndIdNot(any(), any());
    }

    @Test
    void deleteIsSoftAndUsesTheClock() {
        UUID id = UUID.randomUUID();
        Candidate candidate = existingCandidate(0);
        when(repository.findById(id)).thenReturn(Optional.of(candidate));

        service.delete(id);

        assertThat(candidate.getDeletedAt()).isEqualTo(NOW);
        verify(repository, never()).delete(any(Candidate.class));
    }

    @Test
    void searchRejectsUnknownSortField() {
        assertThatThrownBy(() -> service.search(NO_FILTERS, PageRequest.of(0, 20, Sort.by("email"))))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("email");
    }

    @Test
    void searchRejectsTooManyWords() {
        CandidateSearchCriteria criteria =
                new CandidateSearchCriteria("a b c d e f", null, null, null, null, null, null, null, null);

        assertThatThrownBy(() -> service.search(criteria, PageRequest.of(0, 20)))
                .isInstanceOf(InvalidRequestException.class);
    }

    private static Candidate existingCandidate(long version) {
        Candidate candidate = new Candidate();
        com.example.candidates.api.CandidateMapper.apply(aCandidate().build(), candidate);
        ReflectionTestUtils.setField(candidate, "version", version);
        return candidate;
    }
}
