package com.example.candidates.api;

import static com.example.candidates.support.CandidateRequestBuilder.aCandidate;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.endsWith;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.candidates.domain.CandidateStatus;
import com.example.candidates.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

class CandidateApiIntegrationTest extends IntegrationTest {

    private static final String BASE = "/api/v1/candidates";
    private static final RequestPostProcessor RECRUITER = httpBasic("recruiter", "recruiter-pass");

    @Test
    void fullLifecycle() throws Exception {
        // Create
        String location = create(aCandidate().email("Jane.Doe@Example.com").build())
                .andExpect(status().isCreated())
                .andExpect(header().string("ETag", "\"0\""))
                .andExpect(jsonPath("$.email").value("jane.doe@example.com"))
                .andExpect(jsonPath("$.skills[0]").value("java"))
                .andReturn().getResponse().getHeader("Location");

        // Read
        mvc.perform(get(location).with(RECRUITER))
                .andExpect(status().isOk())
                .andExpect(header().string("ETag", "\"0\""))
                .andExpect(jsonPath("$.firstName").value("Jane"))
                .andExpect(jsonPath("$.yearsOfExperience").value(4.5));

        // Update with the current ETag
        var changed = aCandidate().status(CandidateStatus.INTERVIEWING).title("Senior Engineer", "Globex").build();
        mvc.perform(put(location).with(RECRUITER).header("If-Match", "\"0\"")
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(changed)))
                .andExpect(status().isOk())
                .andExpect(header().string("ETag", "\"1\""))
                .andExpect(jsonPath("$.status").value("INTERVIEWING"))
                .andExpect(jsonPath("$.currentCompany").value("Globex"));

        // Delete, after which the candidate is gone
        mvc.perform(delete(location).with(RECRUITER)).andExpect(status().isNoContent());
        mvc.perform(get(location).with(RECRUITER)).andExpect(status().isNotFound());
        mvc.perform(delete(location).with(RECRUITER)).andExpect(status().isNotFound());
    }

    @Test
    void duplicateEmailIsRejectedCaseInsensitively() throws Exception {
        create(aCandidate().email("jane@example.com").build()).andExpect(status().isCreated());

        create(aCandidate().email("JANE@example.com").build())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Duplicate email"));
    }

    @Test
    void emailOfDeletedCandidateCanBeReused() throws Exception {
        String location = create(aCandidate().build()).andReturn().getResponse().getHeader("Location");
        mvc.perform(delete(location).with(RECRUITER)).andExpect(status().isNoContent());

        create(aCandidate().build()).andExpect(status().isCreated());
    }

    @Test
    void staleUpdateIsRejectedSoNoChangeIsLost() throws Exception {
        String location = create(aCandidate().build()).andReturn().getResponse().getHeader("Location");
        String body = json.writeValueAsString(aCandidate().status(CandidateStatus.SCREENING).build());

        // First writer wins and moves the version to 1...
        mvc.perform(put(location).with(RECRUITER).header("If-Match", "\"0\"")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk());

        // ...so a second writer who also read version 0 must refresh first.
        mvc.perform(put(location).with(RECRUITER).header("If-Match", "\"0\"")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isPreconditionFailed());
    }

    @Test
    void newCandidateHasIdenticalCreatedAndUpdatedTimes() throws Exception {
        String body = create(aCandidate().build()).andReturn().getResponse().getContentAsString();
        var node = json.readTree(body);

        assertThat(node.get("updatedAt").asString()).isEqualTo(node.get("createdAt").asString());
    }

    @Test
    void patchChangesOnlyTheFieldsSent() throws Exception {
        String location = create(aCandidate().build()).andReturn().getResponse().getHeader("Location");

        mvc.perform(patch(location).with(RECRUITER).header("If-Match", "\"0\"")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\": \"INTERVIEWING\"}"))
                .andExpect(status().isOk())
                .andExpect(header().string("ETag", "\"1\""))
                .andExpect(jsonPath("$.status").value("INTERVIEWING"))
                .andExpect(jsonPath("$.firstName").value("Jane"))
                .andExpect(jsonPath("$.currentCompany").value("Acme"))
                .andExpect(jsonPath("$.skills.length()").value(2));

        // Changing only the skills collection must still bump the version, or concurrent edits would be lost.
        mvc.perform(patch(location).with(RECRUITER).header("If-Match", "\"1\"")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"skills\": [\"Kotlin\"]}"))
                .andExpect(status().isOk())
                .andExpect(header().string("ETag", "\"2\""))
                .andExpect(jsonPath("$.skills[0]").value("kotlin"));
    }

    @Test
    void patchFollowsTheSameRulesAsPut() throws Exception {
        create(aCandidate().email("taken@example.com").build());
        String location = create(aCandidate().email("mine@example.com").build())
                .andReturn().getResponse().getHeader("Location");

        mvc.perform(patch(location).with(RECRUITER).header("If-Match", "\"0\"")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"email\": \"TAKEN@example.com\"}"))
                .andExpect(status().isConflict());
        mvc.perform(patch(location).with(RECRUITER).header("If-Match", "\"0\"")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"firstName\": \"  \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("firstName"));
        mvc.perform(patch(location).with(RECRUITER).header("If-Match", "\"5\"")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\": \"HIRED\"}"))
                .andExpect(status().isPreconditionFailed());
    }

    @Test
    void createReturnsLocationOfNewResource() throws Exception {
        create(aCandidate().build())
                .andExpect(header().string("Location", org.hamcrest.Matchers.containsString(BASE + "/")))
                .andExpect(jsonPath("$.id").isNotEmpty());
    }

    @Test
    void healthEndpointIsPublic() throws Exception {
        mvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void openApiDocumentIsPublished() throws Exception {
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/v1/candidates']").exists())
                .andExpect(jsonPath("$.info.title", endsWith("API")));
    }

    private ResultActions create(CandidateRequest request) throws Exception {
        return mvc.perform(post(BASE).with(RECRUITER)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(request)));
    }
}
