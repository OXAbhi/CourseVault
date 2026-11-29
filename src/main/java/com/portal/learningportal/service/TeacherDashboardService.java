package com.portal.learningportal.service;

import com.portal.learningportal.dto.TeacherDashboardResponse;
import com.portal.learningportal.dto.TeacherDashboardResponse.CourseSummary;
import com.portal.learningportal.dto.TeacherDashboardResponse.PendingSubmission;
import com.portal.learningportal.dto.TeacherDashboardResponse.UpcomingAssignment;
import com.portal.learningportal.entity.Assignment;
import com.portal.learningportal.entity.Course;
import com.portal.learningportal.entity.EnrollmentStatus;
import com.portal.learningportal.entity.Role;
import com.portal.learningportal.entity.Submission;
import com.portal.learningportal.entity.SubmissionStatus;
import com.portal.learningportal.entity.User;
import com.portal.learningportal.repository.AssignmentRepository;
import com.portal.learningportal.repository.CourseRepository;
import com.portal.learningportal.repository.EnrollmentRepository;
import com.portal.learningportal.repository.SubmissionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class TeacherDashboardService {

    static final int LIST_LIMIT = 5;
    static final Duration UPCOMING_WINDOW = Duration.ofDays(7);

    private final CourseRepository courseRepository;
    private final AssignmentRepository assignmentRepository;
    private final SubmissionRepository submissionRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final CurrentUserService currentUserService;

    public TeacherDashboardService(
            CourseRepository courseRepository,
            AssignmentRepository assignmentRepository,
            SubmissionRepository submissionRepository,
            EnrollmentRepository enrollmentRepository,
            CurrentUserService currentUserService
    ) {
        this.courseRepository = courseRepository;
        this.assignmentRepository = assignmentRepository;
        this.submissionRepository = submissionRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.currentUserService = currentUserService;
    }

    @Transactional(readOnly = true)
    public TeacherDashboardResponse getDashboard() {
        User teacher = currentUserService.requireRole(Role.TEACHER);
        Long teacherId = teacher.getId();

        List<Course> courses = courseRepository.findByTeacherId(teacherId).stream()
                .sorted(Comparator.comparing(Course::getCode))
                .toList();

        Map<Long, Long> studentsPerCourse = new HashMap<>();
        for (Course course : courses) {
            studentsPerCourse.put(course.getId(), (long) enrollmentRepository
                    .findActiveStudentsByCourseId(course.getId(), EnrollmentStatus.ACTIVE).size());
        }

        List<Submission> pending = submissionRepository
                .findByTeacherIdAndStatusNot(teacherId, SubmissionStatus.GRADED);
        Map<Long, Long> pendingPerCourse = pending.stream()
                .collect(Collectors.groupingBy(
                        s -> s.getAssignment().getCourse().getId(),
                        Collectors.counting()));

        Instant now = Instant.now();
        List<Assignment> upcoming = assignmentRepository
                .findPublishedByTeacherIdDueBetween(teacherId, now, now.plus(UPCOMING_WINDOW));

        return TeacherDashboardResponse.builder()
                .courseCount(courses.size())
                .activeStudentCount(enrollmentRepository
                        .countDistinctStudentsByTeacherId(teacherId, EnrollmentStatus.ACTIVE))
                .pendingGradingCount(pending.size())
                .dueThisWeekCount(upcoming.size())
                .courses(courses.stream()
                        .map(c -> CourseSummary.builder()
                                .id(c.getId())
                                .code(c.getCode())
                                .title(c.getTitle())
                                .studentCount(studentsPerCourse.getOrDefault(c.getId(), 0L))
                                .pendingGradingCount(pendingPerCourse.getOrDefault(c.getId(), 0L))
                                .build())
                        .toList())
                .pendingSubmissions(pending.stream()
                        .limit(LIST_LIMIT)
                        .map(TeacherDashboardService::toPendingSubmission)
                        .toList())
                .upcomingAssignments(upcoming.stream()
                        .limit(LIST_LIMIT)
                        .map(a -> UpcomingAssignment.builder()
                                .id(a.getId())
                                .title(a.getTitle())
                                .courseId(a.getCourse().getId())
                                .courseCode(a.getCourse().getCode())
                                .dueAt(a.getDueAt())
                                .submissionCount(submissionRepository.countByAssignmentId(a.getId()))
                                .studentCount(studentsPerCourse.getOrDefault(a.getCourse().getId(), 0L))
                                .build())
                        .toList())
                .build();
    }

    private static PendingSubmission toPendingSubmission(Submission s) {
        User student = s.getStudent();
        return PendingSubmission.builder()
                .submissionId(s.getId())
                .assignmentId(s.getAssignment().getId())
                .assignmentTitle(s.getAssignment().getTitle())
                .courseCode(s.getAssignment().getCourse().getCode())
                .studentUsername(student.getUsername())
                .studentName((student.getFirstName() + " " + student.getLastName()).trim())
                .submittedAt(s.getSubmittedAt())
                .build();
    }
}
