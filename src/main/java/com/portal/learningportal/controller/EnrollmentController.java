package com.portal.learningportal.controller;

import com.portal.learningportal.dto.BulkEnrollmentResponse;
import com.portal.learningportal.dto.EnrollmentCreateRequest;
import com.portal.learningportal.dto.EnrollmentResponse;
import com.portal.learningportal.dto.EnrollmentStatusPatchRequest;
import com.portal.learningportal.service.BulkEnrollmentService;
import com.portal.learningportal.service.EnrollmentService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/enrollments")
@PreAuthorize("hasRole('ADMIN')")
public class EnrollmentController {

    private final EnrollmentService enrollmentService;
    private final BulkEnrollmentService bulkEnrollmentService;

    public EnrollmentController(EnrollmentService enrollmentService, BulkEnrollmentService bulkEnrollmentService) {
        this.enrollmentService = enrollmentService;
        this.bulkEnrollmentService = bulkEnrollmentService;
    }

    @GetMapping
    public List<EnrollmentResponse> listEnrollments() {
        return enrollmentService.listEnrollments();
    }

    @PostMapping
    public ResponseEntity<EnrollmentResponse> createEnrollment(@Valid @RequestBody EnrollmentCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(enrollmentService.createEnrollment(request));
    }

    /**
     * Enroll many existing students into one batch from a CSV of usernames or emails.
     * Use {@code dryRun=true} to preview the per-row outcome without saving anything.
     */
    @PostMapping(path = "/bulk", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public BulkEnrollmentResponse bulkEnroll(
            @RequestParam Long batchId,
            @RequestParam("file") MultipartFile file,
            @RequestParam(defaultValue = "false") boolean dryRun,
            @RequestParam(defaultValue = "false") boolean createMissing
    ) {
        return bulkEnrollmentService.enrollFromCsv(batchId, file, dryRun, createMissing);
    }

    @PatchMapping("/{id}")
    public EnrollmentResponse patchEnrollment(
            @PathVariable Long id,
            @Valid @RequestBody EnrollmentStatusPatchRequest request
    ) {
        return enrollmentService.patchEnrollmentStatus(id, request);
    }
}