package com.portal.learningportal.controller;

import com.portal.learningportal.dto.TeacherDashboardResponse;
import com.portal.learningportal.service.TeacherDashboardService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class TeacherDashboardController {

    private final TeacherDashboardService teacherDashboardService;

    public TeacherDashboardController(TeacherDashboardService teacherDashboardService) {
        this.teacherDashboardService = teacherDashboardService;
    }

    @GetMapping("/api/teacher/dashboard")
    @PreAuthorize("hasRole('TEACHER')")
    public TeacherDashboardResponse getDashboard() {
        return teacherDashboardService.getDashboard();
    }
}
