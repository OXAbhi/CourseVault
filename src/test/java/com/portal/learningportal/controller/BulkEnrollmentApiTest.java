package com.portal.learningportal.controller;

import com.jayway.jsonpath.JsonPath;
import com.portal.learningportal.repository.UserRepository;
import com.portal.learningportal.support.ApiTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Sql(scripts = "/db/demo-users.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_CLASS)
class BulkEnrollmentApiTest {

    private static final String CSV = """
            username,name
            student1,Priya
            student2@portal.local
            student1
            teacher1
            inactive
            ghost-user
            """;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Test
    void dryRunPreviewsWithoutSaving_thenRealRunEnrolls_thenRerunIsIdempotent() throws Exception {
        String adminToken = ApiTestSupport.loginAndGetToken(mockMvc, "admin");
        long batchId = createBatch(adminToken);

        // Dry run: per-row outcomes reported, nothing saved.
        mockMvc.perform(bulk(adminToken, batchId, CSV, true))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dryRun").value(true))
                .andExpect(jsonPath("$.totalRows").value(6))
                .andExpect(jsonPath("$.enrolledCount").value(2))
                .andExpect(jsonPath("$.skippedCount").value(1))
                .andExpect(jsonPath("$.errorCount").value(3))
                .andExpect(jsonPath("$.rows[0].outcome").value("ENROLLED"))
                .andExpect(jsonPath("$.rows[0].line").value(2))
                .andExpect(jsonPath("$.rows[1].studentUsername").value("student2"))
                .andExpect(jsonPath("$.rows[2].outcome").value("DUPLICATE_IN_FILE"))
                .andExpect(jsonPath("$.rows[3].outcome").value("NOT_A_STUDENT"))
                .andExpect(jsonPath("$.rows[4].outcome").value("INACTIVE_ACCOUNT"))
                .andExpect(jsonPath("$.rows[5].outcome").value("NOT_FOUND"));
        mockMvc.perform(get("/api/batches/" + batchId + "/enrollments")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));

        // Real run saves the two valid students.
        mockMvc.perform(bulk(adminToken, batchId, CSV, false))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dryRun").value(false))
                .andExpect(jsonPath("$.enrolledCount").value(2));
        mockMvc.perform(get("/api/batches/" + batchId + "/enrollments")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(jsonPath("$", hasSize(2)));

        // Uploading the same file again changes nothing.
        mockMvc.perform(bulk(adminToken, batchId, CSV, false))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enrolledCount").value(0))
                .andExpect(jsonPath("$.rows[0].outcome").value("ALREADY_ENROLLED"))
                .andExpect(jsonPath("$.rows[1].outcome").value("ALREADY_ENROLLED"));
    }

    @Test
    void createMissing_createsStudentAccountsThatCanLogIn() throws Exception {
        String adminToken = ApiTestSupport.loginAndGetToken(mockMvc, "admin");
        long batchId = createBatch(adminToken);
        String tag = UUID.randomUUID().toString().substring(0, 6);
        String csv = """
                Name,Username,Email,Roll No
                Priya Sharma,student1,student1@portal.local,CS001
                Rahul Mehta,rahul%1$s,rahul%1$s@example.com,CS014
                Kavya Pillai,,kavya%1$s@example.com,CS017
                Kavya Again,,KAVYA%1$s@example.com,CS018
                No Email,nomail%1$s,,CS019
                """.formatted(tag);

        // Without the flag, new people are just NOT_FOUND.
        mockMvc.perform(bulk(adminToken, batchId, csv, true))
                .andExpect(jsonPath("$.rows[1].outcome").value("NOT_FOUND"));

        // Dry run with the flag: previews creation, saves nothing, returns no passwords.
        mockMvc.perform(bulk(adminToken, batchId, csv, true, true))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enrolledCount").value(1))
                .andExpect(jsonPath("$.createdCount").value(2))
                .andExpect(jsonPath("$.rows[1].outcome").value("CREATED"))
                .andExpect(jsonPath("$.rows[1].temporaryPassword").doesNotExist())
                .andExpect(jsonPath("$.rows[2].studentUsername").value("kavya" + tag))
                .andExpect(jsonPath("$.rows[3].outcome").value("DUPLICATE_IN_FILE"))
                .andExpect(jsonPath("$.rows[4].outcome").value("CANNOT_CREATE"));
        org.assertj.core.api.Assertions.assertThat(userRepository.findByUsername("rahul" + tag)).isEmpty();

        // Real run: accounts exist, are enrolled, and the temporary password works.
        MvcResult real = mockMvc.perform(bulk(adminToken, batchId, csv, false, true))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.createdCount").value(2))
                .andExpect(jsonPath("$.rows[1].studentEmail").value("rahul" + tag + "@example.com"))
                .andReturn();
        String password = JsonPath.read(real.getResponse().getContentAsString(), "$.rows[1].temporaryPassword");
        var rahul = userRepository.findByUsername("rahul" + tag).orElseThrow();
        org.assertj.core.api.Assertions.assertThat(rahul.getFirstName()).isEqualTo("Rahul");
        org.assertj.core.api.Assertions.assertThat(rahul.getLastName()).isEqualTo("Mehta");

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"rahul%s","password":"%s"}
                                """.formatted(tag, password)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/batches/" + batchId + "/enrollments")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(jsonPath("$", hasSize(3)));

        // Re-upload: everyone already enrolled, nothing created twice.
        mockMvc.perform(bulk(adminToken, batchId, csv, false, true))
                .andExpect(jsonPath("$.createdCount").value(0))
                .andExpect(jsonPath("$.rows[1].outcome").value("ALREADY_ENROLLED"))
                .andExpect(jsonPath("$.rows[2].outcome").value("ALREADY_ENROLLED"));
    }

    @Test
    void nonAdminIsForbidden() throws Exception {
        String adminToken = ApiTestSupport.loginAndGetToken(mockMvc, "admin");
        long batchId = createBatch(adminToken);
        String teacherToken = ApiTestSupport.loginAndGetToken(mockMvc, "teacher1");

        mockMvc.perform(bulk(teacherToken, batchId, "student1", false))
                .andExpect(status().isForbidden());
    }

    @Test
    void emptyCsvIsBadRequest() throws Exception {
        String adminToken = ApiTestSupport.loginAndGetToken(mockMvc, "admin");
        long batchId = createBatch(adminToken);

        mockMvc.perform(bulk(adminToken, batchId, "username\n\n", false))
                .andExpect(status().isBadRequest());
    }

    @Test
    void unknownBatchIsNotFound() throws Exception {
        String adminToken = ApiTestSupport.loginAndGetToken(mockMvc, "admin");

        mockMvc.perform(bulk(adminToken, 999_999_999L, "student1", false))
                .andExpect(status().isNotFound());
    }

    private org.springframework.test.web.servlet.RequestBuilder bulk(String token, long batchId, String csv, boolean dryRun) {
        return bulk(token, batchId, csv, dryRun, false);
    }

    private org.springframework.test.web.servlet.RequestBuilder bulk(
            String token, long batchId, String csv, boolean dryRun, boolean createMissing) {
        MockMultipartFile file = new MockMultipartFile(
                "file", "students.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8));
        return multipart("/api/enrollments/bulk")
                .file(file)
                .param("batchId", String.valueOf(batchId))
                .param("dryRun", String.valueOf(dryRun))
                .param("createMissing", String.valueOf(createMissing))
                .header("Authorization", "Bearer " + token);
    }

    private long createBatch(String adminToken) throws Exception {
        long teacher1Id = userRepository.findByUsername("teacher1").orElseThrow().getId();
        String code = "BULK-" + UUID.randomUUID().toString().substring(0, 8);

        MvcResult course = mockMvc.perform(post("/api/courses")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"code":"%s","title":"Bulk test","description":"x","teacherId":%d}
                                """.formatted(code, teacher1Id)))
                .andExpect(status().isCreated())
                .andReturn();
        long courseId = ((Number) JsonPath.read(course.getResponse().getContentAsString(), "$.id")).longValue();

        MvcResult batch = mockMvc.perform(post("/api/courses/" + courseId + "/batches")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"%s-A","academicYear":"2025-26"}
                                """.formatted(code)))
                .andExpect(status().isCreated())
                .andReturn();
        return ((Number) JsonPath.read(batch.getResponse().getContentAsString(), "$.id")).longValue();
    }
}
