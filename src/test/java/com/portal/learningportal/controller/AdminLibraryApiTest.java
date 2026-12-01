package com.portal.learningportal.controller;

import com.jayway.jsonpath.JsonPath;
import com.portal.learningportal.dto.CloudinaryUploadResult;
import com.portal.learningportal.entity.CloudinaryResourceType;
import com.portal.learningportal.repository.UserRepository;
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
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Sql(scripts = "/db/demo-users.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_CLASS)
class AdminLibraryApiTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @MockitoBean
    private CloudinaryService cloudinaryService;

    @Test
    void adminSeesFilesFromEveryTeacherIncludingUnpublished() throws Exception {
        when(cloudinaryService.upload(any(), any())).thenAnswer(inv -> CloudinaryUploadResult.builder()
                .publicId("lib/" + UUID.randomUUID())
                .secureUrl("https://res.cloudinary.com/demo/raw/upload/v1/lib.pdf")
                .cloudinaryResourceType(inv.getArgument(1))
                .build());

        String adminToken = ApiTestSupport.loginAndGetToken(mockMvc, "admin");
        long course1 = createCourse(adminToken, "teacher1");
        long course2 = createCourse(adminToken, "teacher2");

        String t1 = ApiTestSupport.loginAndGetToken(mockMvc, "teacher1");
        String t2 = ApiTestSupport.loginAndGetToken(mockMvc, "teacher2");
        long noteId = upload(t1, course1, "Lib Note T1", "NOTE", true);
        long draftId = upload(t2, course2, "Lib Draft T2", "OTHER", false);

        MvcResult res = mockMvc.perform(get("/api/admin/library").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn();
        List<Map<String, Object>> items = JsonPath.read(res.getResponse().getContentAsString(), "$");
        Map<String, Object> note = items.stream().filter(i -> ((Number) i.get("id")).longValue() == noteId).findFirst().orElseThrow();
        Map<String, Object> draft = items.stream().filter(i -> ((Number) i.get("id")).longValue() == draftId).findFirst().orElseThrow();

        assertThat(note.get("uploadedByUsername")).isEqualTo("teacher1");
        assertThat(note.get("uploadedByName")).isEqualTo("Asha Rao");
        assertThat(note.get("courseTitle")).isEqualTo("Library test");
        assertThat(draft.get("uploadedByUsername")).isEqualTo("teacher2");
        assertThat(draft.get("published")).isEqualTo(false);
        assertThat(note).doesNotContainKey("secureUrl");

        // Admin can open any file, even an unpublished one from another teacher's course.
        mockMvc.perform(get("/api/resources/" + draftId + "/access").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.secureUrl").isNotEmpty());
    }

    @Test
    void teachersAndStudentsAreForbidden() throws Exception {
        for (String user : List.of("teacher1", "student1")) {
            String token = ApiTestSupport.loginAndGetToken(mockMvc, user);
            mockMvc.perform(get("/api/admin/library").header("Authorization", "Bearer " + token))
                    .andExpect(status().isForbidden());
        }
    }

    private long createCourse(String adminToken, String teacher) throws Exception {
        long teacherId = userRepository.findByUsername(teacher).orElseThrow().getId();
        MvcResult r = mockMvc.perform(post("/api/courses")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"code":"LIB-%s","title":"Library test","teacherId":%d}
                                """.formatted(UUID.randomUUID().toString().substring(0, 8), teacherId)))
                .andExpect(status().isCreated())
                .andReturn();
        return ((Number) JsonPath.read(r.getResponse().getContentAsString(), "$.id")).longValue();
    }

    private long upload(String token, long courseId, String title, String type, boolean published) throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "f.pdf", "application/pdf", "%PDF-1.4 x".getBytes());
        MvcResult r = mockMvc.perform(multipart("/api/courses/" + courseId + "/resources")
                        .file(file)
                        .param("title", title)
                        .param("resourceType", type)
                        .param("published", String.valueOf(published))
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isCreated())
                .andReturn();
        return ((Number) JsonPath.read(r.getResponse().getContentAsString(), "$.id")).longValue();
    }
}
