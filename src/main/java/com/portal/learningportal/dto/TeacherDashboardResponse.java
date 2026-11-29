package com.portal.learningportal.dto;

import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.List;

@Getter
@Builder
public class TeacherDashboardResponse {

    private final long courseCount;
    private final long activeStudentCount;
    private final long pendingGradingCount;
    private final long dueThisWeekCount;
    private final List<CourseSummary> courses;
    private final List<PendingSubmission> pendingSubmissions;
    private final List<UpcomingAssignment> upcomingAssignments;

    @Getter
    @Builder
    public static class CourseSummary {
        private final Long id;
        private final String code;
        private final String title;
        private final long studentCount;
        private final long pendingGradingCount;
    }

    @Getter
    @Builder
    public static class PendingSubmission {
        private final Long submissionId;
        private final Long assignmentId;
        private final String assignmentTitle;
        private final String courseCode;
        private final String studentUsername;
        private final String studentName;
        private final Instant submittedAt;
    }

    @Getter
    @Builder
    public static class UpcomingAssignment {
        private final Long id;
        private final String title;
        private final Long courseId;
        private final String courseCode;
        private final Instant dueAt;
        private final long submissionCount;
        private final long studentCount;
    }
}
