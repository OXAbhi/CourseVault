package com.portal.learningportal.controller;

import com.portal.learningportal.dto.NoteAskRequest;
import com.portal.learningportal.dto.NoteAskResponse;
import com.portal.learningportal.dto.ResourceAccessResponse;
import com.portal.learningportal.dto.ResourceResponse;
import com.portal.learningportal.service.CourseResourceService;
import com.portal.learningportal.service.NoteAskService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/resources")
public class ResourceController {

    private final CourseResourceService courseResourceService;
    private final NoteAskService noteAskService;

    public ResourceController(CourseResourceService courseResourceService, NoteAskService noteAskService) {
        this.courseResourceService = courseResourceService;
        this.noteAskService = noteAskService;
    }

    @GetMapping("/{id}")
    public ResourceResponse getResource(@PathVariable Long id) {
        return courseResourceService.getResource(id);
    }

    @GetMapping("/{id}/access")
    public ResourceAccessResponse getResourceAccess(@PathVariable Long id) {
        return courseResourceService.getResourceAccess(id);
    }

    @PostMapping("/{id}/ask")
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<NoteAskResponse> ask(
            @PathVariable Long id,
            @Valid @RequestBody NoteAskRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(noteAskService.ask(id, request));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('TEACHER','ADMIN')")
    public ResponseEntity<Void> deleteResource(@PathVariable Long id) {
        courseResourceService.deleteResource(id);
        return ResponseEntity.noContent().build();
    }
}