package com.portal.learningportal.controller;

import com.jayway.jsonpath.JsonPath;
import com.portal.learningportal.dto.CloudinaryUploadResult;
import com.portal.learningportal.entity.CloudinaryResourceType;
import com.portal.learningportal.service.CloudinaryService;
import com.portal.learningportal.support.ApiTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Seed data: teacher1 teaches CS-DSA-101 (student1 enrolled); teacher2 teaches CS-WEB-201 (student2 enrolled).
 * Re-seeded before each test so counts start from zero.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Sql(scripts = {"/db/demo-users.sql", "/db/demo-cs-catalog.sql"}, executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
class TeacherDashboardApiTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CloudinaryService cloudinaryService;

    @Test
    void teacherDashboard_tracksPendingGradingAndUpcomingDeadlines() throws Exception {
        when(cloudinaryService.upload(any(), eq(CloudinaryResourceType.raw)))
                .thenReturn(CloudinaryUploadResult.builder()
                        .publicId("submissions/dash1")
                        .secureUrl("https://res.cloudinary.com/demo/raw/upload/v1/submissions/dash1.pdf")
                        .cloudinaryResourceType(CloudinaryResourceType.raw)
                        .build());

        String teacherToken = ApiTestSupport.loginAndGetToken(mockMvc, "teacher1");

        mockMvc.perform(get("/api/teacher/dashboard")
                        .header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.courseCount").value(1))
                .andExpect(jsonPath("$.activeStudentCount").value(1))
                .andExpect(jsonPath("$.pendingGradingCount").value(0))
                .andExpect(jsonPath("$.dueThisWeekCount").value(0))
                .andExpect(jsonPath("$.courses[0].code").value("CS-DSA-101"))
                .andExpect(jsonPath("$.courses[0].studentCount").value(1))
                .andExpect(jsonPath("$.pendingSubmissions.length()").value(0));

        long courseId = ((Number) JsonPath.read(
                mockMvc.perform(get("/api/courses")
                                .header("Authorization", "Bearer " + teacherToken))
                        .andReturn().getResponse().getContentAsString(),
                "$[0].id")).longValue();

        // Due in 2 days -> inside the 7-day window; due in 30 days -> outside it.
        long assignmentId = createAssignment(teacherToken, courseId, "Dashboard lab", 2);
        createAssignment(teacherToken, courseId, "Far future lab", 30);

        String studentToken = ApiTestSupport.loginAndGetToken(mockMvc, "student1");
        String submitted = mockMvc.perform(multipart("/api/assignments/" + assignmentId + "/submissions")
                        .file(new MockMultipartFile("file", "lab.pdf", "application/pdf", "%PDF-1.4".getBytes()))
                        .with(request -> {
                            request.setMethod("POST");
                            request.addHeader("Authorization", "Bearer " + studentToken);
                            return request;
                        }))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long submissionId = ((Number) JsonPath.read(submitted, "$.id")).longValue();

        mockMvc.perform(get("/api/teacher/dashboard")
                        .header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pendingGradingCount").value(1))
                .andExpect(jsonPath("$.courses[0].pendingGradingCount").value(1))
                .andExpect(jsonPath("$.pendingSubmissions[0].submissionId").value(submissionId))
                .andExpect(jsonPath("$.pendingSubmissions[0].assignmentId").value(assignmentId))
                .andExpect(jsonPath("$.pendingSubmissions[0].studentUsername").value("student1"))
                .andExpect(jsonPath("$.pendingSubmissions[0].studentName").value("Priya Sharma"))
                .andExpect(jsonPath("$.dueThisWeekCount").value(1))
                .andExpect(jsonPath("$.upcomingAssignments.length()").value(1))
                .andExpect(jsonPath("$.upcomingAssignments[0].title").value("Dashboard lab"))
                .andExpect(jsonPath("$.upcomingAssignments[0].submissionCount").value(1))
                .andExpect(jsonPath("$.upcomingAssignments[0].studentCount").value(1));

        mockMvc.perform(put("/api/submissions/" + submissionId + "/grade")
                        .header("Authorization", "Bearer " + teacherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"marks":9,"feedback":"Nice"}
                                """))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/teacher/dashboard")
                        .header("Authorization", "Bearer " + teacherToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pendingGradingCount").value(0))
                .andExpect(jsonPath("$.pendingSubmissions.length()").value(0));
    }

    @Test
    void teacherDashboard_onlyShowsOwnCourses() throws Exception {
        String teacher2Token = ApiTestSupport.loginAndGetToken(mockMvc, "teacher2");
        mockMvc.perform(get("/api/teacher/dashboard")
                        .header("Authorization", "Bearer " + teacher2Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.courseCount").value(1))
                .andExpect(jsonPath("$.courses[0].code").value("CS-WEB-201"));
    }

    @Test
    void teacherDashboard_forbiddenForStudentAndAdmin() throws Exception {
        String studentToken = ApiTestSupport.loginAndGetToken(mockMvc, "student1");
        mockMvc.perform(get("/api/teacher/dashboard")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isForbidden());

        String adminToken = ApiTestSupport.loginAndGetToken(mockMvc, "admin");
        mockMvc.perform(get("/api/teacher/dashboard")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void teacherDashboard_requiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/teacher/dashboard"))
                .andExpect(status().isUnauthorized());
    }

    private long createAssignment(String teacherToken, long courseId, String title, long dueInDays)
            throws Exception {
        String body = mockMvc.perform(multipart("/api/courses/" + courseId + "/assignments")
                        .param("title", title)
                        .param("dueAt", Instant.now().plusSeconds(dueInDays * 24 * 3600).toString())
                        .param("maxMarks", "10")
                        .param("published", "true")
                        .with(request -> {
                            request.setMethod("POST");
                            request.addHeader("Authorization", "Bearer " + teacherToken);
                            return request;
                        }))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }
}
