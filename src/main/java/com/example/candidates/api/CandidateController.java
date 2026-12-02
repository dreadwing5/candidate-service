package com.example.candidates.api;

import com.example.candidates.service.CandidateService;
import com.example.candidates.service.InvalidRequestException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/api/v1/candidates")
@Tag(name = "Candidates")
public class CandidateController {

    private final CandidateService service;

    public CandidateController(CandidateService service) {
        this.service = service;
    }

    @PostMapping
    @Operation(summary = "Create a candidate")
    public ResponseEntity<CandidateResponse> create(@Valid @RequestBody CandidateRequest request) {
        CandidateResponse created = service.create(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).eTag(etag(created)).body(created);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a candidate", description = "The ETag header carries the version to send as If-Match when updating.")
    public ResponseEntity<CandidateResponse> get(@PathVariable UUID id) {
        CandidateResponse candidate = service.get(id);
        return ResponseEntity.ok().eTag(etag(candidate)).body(candidate);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Replace a candidate",
            description = "Requires If-Match with the ETag from the last read. Returns 412 if the candidate changed since.")
    public ResponseEntity<CandidateResponse> update(
            @PathVariable UUID id,
            @Parameter(description = "ETag from the last GET, e.g. \"3\"", required = true)
                    @RequestHeader(value = HttpHeaders.IF_MATCH, required = false)
                    String ifMatch,
            @Valid @RequestBody CandidateRequest request) {
        CandidateResponse updated = service.update(id, requireVersion(ifMatch), request);
        return ResponseEntity.ok().eTag(etag(updated)).body(updated);
    }

    @PatchMapping("/{id}")
    @Operation(summary = "Partially update a candidate",
            description = "Only the fields sent are changed, e.g. {\"status\": \"INTERVIEWING\"}. "
                    + "Requires If-Match like PUT. Null or missing fields are left unchanged.")
    public ResponseEntity<CandidateResponse> patch(
            @PathVariable UUID id,
            @Parameter(description = "ETag from the last GET, e.g. \"3\"", required = true)
                    @RequestHeader(value = HttpHeaders.IF_MATCH, required = false)
                    String ifMatch,
            @Valid @RequestBody CandidatePatchRequest patch) {
        CandidateResponse updated = service.patch(id, requireVersion(ifMatch), patch);
        return ResponseEntity.ok().eTag(etag(updated)).body(updated);
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete a candidate")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping
    @Operation(summary = "Search and filter candidates",
            description = "All filters are optional and combined with AND. Sortable fields: createdAt, updatedAt, "
                    + "lastName, yearsOfExperience, noticePeriodDays.")
    public PageResponse<CandidateResponse> search(
            @Valid @ParameterObject CandidateSearchCriteria criteria,
            @ParameterObject @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC)
                    Pageable pageable) {
        return service.search(criteria, pageable);
    }

    private static String etag(CandidateResponse candidate) {
        return "\"" + candidate.version() + "\"";
    }

    /** Writes must say which version they were based on; blind overwrites are refused (428). */
    private static long requireVersion(String ifMatch) {
        if (ifMatch == null || ifMatch.isBlank()) {
            throw new PreconditionRequiredException();
        }
        return parseVersion(ifMatch);
    }

    /** Accepts "3", "\"3\"" and the weak form W/"3". */
    static long parseVersion(String ifMatch) {
        String value = ifMatch.trim();
        if (value.startsWith("W/")) {
            value = value.substring(2);
        }
        value = value.replace("\"", "");
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException e) {
            throw new InvalidRequestException("If-Match must contain the candidate's ETag, e.g. \"3\"");
        }
    }
}
