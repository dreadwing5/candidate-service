package com.example.candidates.api;

import static com.example.candidates.support.CandidateRequestBuilder.aCandidate;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.matchesPattern;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.candidates.config.CorrelationIdFilter;
import com.example.candidates.config.SecurityConfig;
import com.example.candidates.domain.CandidateStatus;
import com.example.candidates.service.CandidateNotFoundException;
import com.example.candidates.service.CandidateService;
import com.example.candidates.service.InvalidRequestException;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import tools.jackson.databind.json.JsonMapper;

/** Web layer only: routing, validation, error format and security rules. The service is mocked. */
@WebMvcTest(CandidateController.class)
@Import(SecurityConfig.class)
class CandidateControllerTest {

    private static final String BASE = "/api/v1/candidates";
    private static final RequestPostProcessor RECRUITER = httpBasic("recruiter", "recruiter-pass");
    private static final RequestPostProcessor VIEWER = httpBasic("viewer", "viewer-pass");

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JsonMapper json;

    @MockitoBean
    private CandidateService service;

    @Test
    void requestsWithoutCredentialsAreRejected() throws Exception {
        mvc.perform(get(BASE)).andExpect(status().isUnauthorized());
    }

    @Test
    void viewerCanReadButNotWrite() throws Exception {
        when(service.get(any())).thenThrow(new CandidateNotFoundException(UUID.randomUUID()));
        mvc.perform(get(BASE + "/" + UUID.randomUUID()).with(VIEWER)).andExpect(status().isNotFound());

        mvc.perform(post(BASE).with(VIEWER).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(aCandidate().build())))
                .andExpect(status().isForbidden());
        mvc.perform(delete(BASE + "/" + UUID.randomUUID()).with(VIEWER)).andExpect(status().isForbidden());
    }

    @Test
    void invalidBodyReturnsFieldErrors() throws Exception {
        var invalid = aCandidate().name(" ", "Doe").email("not-an-email").experience("-1").phone("abc").build();

        mvc.perform(post(BASE).with(RECRUITER).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(invalid)))
                .andExpect(status().isBadRequest())
                .andExpect(header().string("Content-Type", "application/problem+json"))
                .andExpect(jsonPath("$.title").value("Validation failed"))
                .andExpect(jsonPath("$.errors[*].field").value(hasItem("firstName")))
                .andExpect(jsonPath("$.errors[*].field").value(hasItem("email")))
                .andExpect(jsonPath("$.errors[*].field").value(hasItem("yearsOfExperience")))
                .andExpect(jsonPath("$.errors[*].field").value(hasItem("phone")));
        verifyNoInteractions(service);
    }

    @Test
    void malformedJsonIsABadRequest() throws Exception {
        mvc.perform(post(BASE).with(RECRUITER).contentType(MediaType.APPLICATION_JSON).content("{ not json"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void unknownEnumValueInBodyIsABadRequest() throws Exception {
        String body = json.writeValueAsString(aCandidate().build()).replace("\"NEW\"", "\"PROMOTED\"");

        mvc.perform(post(BASE).with(RECRUITER).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());
    }

    @Test
    void invalidSearchParametersReturnFieldErrors() throws Exception {
        mvc.perform(get(BASE).with(VIEWER).param("status", "PROMOTED"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("status"))
                .andExpect(jsonPath("$.errors[0].message").value("has an invalid value"));

        mvc.perform(get(BASE).with(VIEWER).param("minExperience", "8").param("maxExperience", "2"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("experienceRangeValid"));
    }

    @Test
    void serviceRuleViolationsBecomeBadRequests() throws Exception {
        when(service.search(any(), any())).thenThrow(new InvalidRequestException("Cannot sort by 'email'"));

        mvc.perform(get(BASE).with(VIEWER).param("sort", "email"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Cannot sort by 'email'"));
    }

    @Test
    void malformedIdIsABadRequest() throws Exception {
        mvc.perform(get(BASE + "/not-a-uuid").with(VIEWER))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("'id' has an invalid value"));
    }

    @Test
    void updateWithoutIfMatchIsRejected() throws Exception {
        mvc.perform(put(BASE + "/" + UUID.randomUUID()).with(RECRUITER).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(aCandidate().build())))
                .andExpect(status().isPreconditionRequired());
        verifyNoInteractions(service);
    }

    @Test
    void patchRequiresIfMatchAndRecruiterRole() throws Exception {
        String url = BASE + "/" + UUID.randomUUID();
        mvc.perform(patch(url).with(RECRUITER).contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"HIRED\"}"))
                .andExpect(status().isPreconditionRequired());
        mvc.perform(patch(url).with(VIEWER).header("If-Match", "\"0\"")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"HIRED\"}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }

    @Test
    void updatePassesIfMatchVersionToService() throws Exception {
        UUID id = UUID.randomUUID();
        when(service.update(eq(id), eq(7L), any())).thenReturn(response(id, 8));

        mvc.perform(put(BASE + "/" + id).with(RECRUITER).header("If-Match", "\"7\"")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(aCandidate().build())))
                .andExpect(status().isOk())
                .andExpect(header().string("ETag", "\"8\""));
    }

    @Test
    void unexpectedErrorsDoNotLeakDetails() throws Exception {
        when(service.get(any())).thenThrow(new IllegalStateException("connection string: secret"));

        mvc.perform(get(BASE + "/" + UUID.randomUUID()).with(VIEWER))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("secret"))));
    }

    @Test
    void correlationIdIsEchoedOrGenerated() throws Exception {
        mvc.perform(get(BASE).with(VIEWER).header(CorrelationIdFilter.HEADER, "abc-123"))
                .andExpect(status().isOk())
                .andExpect(header().string(CorrelationIdFilter.HEADER, "abc-123"));

        // Values outside the safe format are replaced rather than written to the logs.
        mvc.perform(get(BASE).with(VIEWER).header(CorrelationIdFilter.HEADER, "abc 123; drop"))
                .andExpect(status().isOk())
                .andExpect(header().string(CorrelationIdFilter.HEADER, matchesPattern("[0-9a-f-]{36}")));
    }

    @Test
    void controlCharactersInHeadersAreABadRequestNotAServerError() throws Exception {
        // Rejected by Spring Security's firewall before reaching our code: it must not surface as a 500.
        mvc.perform(get(BASE).with(VIEWER).header(CorrelationIdFilter.HEADER, "abc\nFAKE LOG LINE"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void parseVersionAcceptsCommonEtagForms() {
        assertThat(CandidateController.parseVersion("3")).isEqualTo(3);
        assertThat(CandidateController.parseVersion("\"3\"")).isEqualTo(3);
        assertThat(CandidateController.parseVersion("W/\"3\"")).isEqualTo(3);
        assertThatThrownBy(() -> CandidateController.parseVersion("\"abc\""))
                .isInstanceOf(InvalidRequestException.class);
    }

    private static CandidateResponse response(UUID id, long version) {
        return new CandidateResponse(id, "Jane", "Doe", "jane.doe@example.com", null, null, null, null, null,
                java.math.BigDecimal.ONE, null, CandidateStatus.NEW, null, java.util.List.of(), version, null, null);
    }
}
