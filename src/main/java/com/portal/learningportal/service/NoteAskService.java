package com.portal.learningportal.service;

import com.portal.learningportal.dto.NoteAskRequest;
import com.portal.learningportal.dto.NoteAskResponse;
import com.portal.learningportal.dto.PdfPageText;
import com.portal.learningportal.entity.NoteAskLog;
import com.portal.learningportal.entity.Resource;
import com.portal.learningportal.entity.ResourceType;
import com.portal.learningportal.entity.Role;
import com.portal.learningportal.entity.User;
import com.portal.learningportal.exception.BadRequestException;
import com.portal.learningportal.exception.ForbiddenException;
import com.portal.learningportal.exception.NoteAskRateLimitException;
import com.portal.learningportal.exception.ResourceNotFoundException;
import com.portal.learningportal.repository.NoteAskLogRepository;
import com.portal.learningportal.repository.ResourceRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.stream.Collectors;

@Service
public class NoteAskService {

    private static final int RATE_LIMIT_PER_HOUR = 20;

    private final ResourceRepository resourceRepository;
    private final NoteAskLogRepository noteAskLogRepository;
    private final CurrentUserService currentUserService;
    private final CourseAccessService courseAccessService;
    private final ResourcePdfCacheService resourcePdfCacheService;
    private final PageRelevanceService pageRelevanceService;
    private final OpenAiService openAiService;

    public NoteAskService(
            ResourceRepository resourceRepository,
            NoteAskLogRepository noteAskLogRepository,
            CurrentUserService currentUserService,
            CourseAccessService courseAccessService,
            ResourcePdfCacheService resourcePdfCacheService,
            PageRelevanceService pageRelevanceService,
            OpenAiService openAiService
    ) {
        this.resourceRepository = resourceRepository;
        this.noteAskLogRepository = noteAskLogRepository;
        this.currentUserService = currentUserService;
        this.courseAccessService = courseAccessService;
        this.resourcePdfCacheService = resourcePdfCacheService;
        this.pageRelevanceService = pageRelevanceService;
        this.openAiService = openAiService;
    }

    @Transactional
    public NoteAskResponse ask(Long resourceId, NoteAskRequest request) {
        User student = currentUserService.requireRole(Role.STUDENT);
        Resource resource = resourceRepository.findByIdWithDetails(resourceId)
                .orElseThrow(() -> new ResourceNotFoundException("Resource not found"));
        courseAccessService.requireReadableCourse(student, resource.getCourse().getId());
        if (!Boolean.TRUE.equals(resource.getIsPublished())) {
            throw new ForbiddenException("This material is not available yet.");
        }
        if (!isPdfNote(resource)) {
            throw new BadRequestException("You can only ask questions about PDF notes.");
        }
        enforceRateLimit(student.getId());

        List<PdfPageText> allPages = resourcePdfCacheService.ensurePages(resource);
        List<PdfPageText> picked = pageRelevanceService.pickRelevantPages(request.question().trim(), allPages);
        if (picked.isEmpty()) {
            throw new BadRequestException("No readable pages found in this PDF.");
        }

        String answer = openAiService.askFromNotes(resource.getTitle(), picked, request.question().trim());
        List<Integer> sourcePages = picked.stream().map(PdfPageText::pageNumber).toList();
        Instant askedAt = Instant.now();

        noteAskLogRepository.save(NoteAskLog.builder()
                .resource(resource)
                .student(student)
                .question(request.question().trim())
                .answer(answer)
                .sourcePages(sourcePages.stream().map(String::valueOf).collect(Collectors.joining(",")))
                .createdAt(askedAt)
                .build());

        return NoteAskResponse.builder()
                .answer(answer)
                .sourcePages(sourcePages)
                .resourceId(resourceId)
                .askedAt(askedAt)
                .build();
    }

    private void enforceRateLimit(Long studentId) {
        Instant since = Instant.now().minus(1, ChronoUnit.HOURS);
        long count = noteAskLogRepository.countByStudentIdAndCreatedAtAfter(studentId, since);
        if (count >= RATE_LIMIT_PER_HOUR) {
            throw new NoteAskRateLimitException("You can ask up to 20 questions per hour. Try again later.");
        }
    }

    private static boolean isPdfNote(Resource resource) {
        if (resource.getResourceType() == ResourceType.LECTURE) {
            return false;
        }
        String mime = resource.getMimeType();
        if (mime != null && mime.toLowerCase().contains("pdf")) {
            return true;
        }
        String url = resource.getSecureUrl();
        return url != null && url.toLowerCase().contains(".pdf");
    }
}