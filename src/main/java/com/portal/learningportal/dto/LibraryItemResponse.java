package com.portal.learningportal.dto;

import com.portal.learningportal.entity.CloudinaryResourceType;
import com.portal.learningportal.entity.Resource;
import com.portal.learningportal.entity.ResourceType;
import com.portal.learningportal.entity.User;

import java.time.Instant;
import java.util.List;

/** One uploaded file in the admin library, with the course and uploader details the admin needs. */
public record LibraryItemResponse(
        Long id,
        String title,
        String description,
        ResourceType resourceType,
        String mimeType,
        Long fileSize,
        CloudinaryResourceType cloudinaryResourceType,
        boolean published,
        Instant createdAt,
        Long courseId,
        String courseCode,
        String courseTitle,
        String courseTeacherName,
        Long uploadedById,
        String uploadedByUsername,
        String uploadedByName,
        List<String> tags
) {

    public static LibraryItemResponse from(Resource r) {
        User uploader = r.getUploadedBy();
        User teacher = r.getCourse().getTeacher();
        return new LibraryItemResponse(
                r.getId(),
                r.getTitle(),
                r.getDescription(),
                r.getResourceType(),
                r.getMimeType(),
                r.getFileSize(),
                r.getCloudinaryResourceType(),
                Boolean.TRUE.equals(r.getIsPublished()),
                r.getCreatedAt(),
                r.getCourse().getId(),
                r.getCourse().getCode(),
                r.getCourse().getTitle(),
                teacher == null ? null : fullName(teacher),
                uploader.getId(),
                uploader.getUsername(),
                fullName(uploader),
                r.getTags().stream().map(t -> t.getName()).sorted().toList()
        );
    }

    private static String fullName(User u) {
        return (u.getFirstName() + " " + u.getLastName()).trim();
    }
}
