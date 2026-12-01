package com.portal.learningportal.controller;

import com.portal.learningportal.dto.LibraryItemResponse;
import com.portal.learningportal.service.CourseResourceService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Admin-only view of every file teachers have uploaded (notes, lectures, other), across all courses.
 * Opening a file uses {@code GET /api/resources/{id}/access}; deleting uses {@code DELETE /api/resources/{id}}.
 */
@RestController
@RequestMapping("/api/admin/library")
@PreAuthorize("hasRole('ADMIN')")
public class AdminLibraryController {

    private final CourseResourceService courseResourceService;

    public AdminLibraryController(CourseResourceService courseResourceService) {
        this.courseResourceService = courseResourceService;
    }

    @GetMapping
    public List<LibraryItemResponse> list() {
        return courseResourceService.listLibrary();
    }
}
