package com.portal.learningportal.dto;

import java.util.List;

/**
 * Result of a CSV bulk enrollment. With {@code dryRun=true} nothing is saved and the outcomes
 * describe what would happen.
 */
public record BulkEnrollmentResponse(
        Long batchId,
        String batchName,
        String courseCode,
        boolean dryRun,
        boolean createMissing,
        int totalRows,
        int enrolledCount,
        int createdCount,
        int reactivatedCount,
        int skippedCount,
        int errorCount,
        List<Row> rows
) {

    public enum Outcome {
        /** Existing student newly enrolled (or would be, in a dry run). */
        ENROLLED,
        /** New student account created and enrolled (createMissing=true). */
        CREATED,
        /** Existing DROPPED enrollment set back to ACTIVE. */
        REACTIVATED,
        /** Already actively enrolled in this batch — nothing to do. */
        ALREADY_ENROLLED,
        /** Same student appears earlier in the file. */
        DUPLICATE_IN_FILE,
        NOT_FOUND,
        /** createMissing=true but the row lacks a usable email/username. */
        CANNOT_CREATE,
        NOT_A_STUDENT,
        INACTIVE_ACCOUNT
    }

    /**
     * @param temporaryPassword only for {@link Outcome#CREATED} on a real (non-dry) run; shown once so the
     *                          admin can hand it to the student.
     */
    public record Row(
            int line,
            String value,
            Long studentId,
            String studentUsername,
            Outcome outcome,
            String message,
            String temporaryPassword,
            String studentEmail
    ) {
        public Row(int line, String value, Long studentId, String studentUsername, Outcome outcome,
                   String message, String temporaryPassword) {
            this(line, value, studentId, studentUsername, outcome, message, temporaryPassword, null);
        }
    }
}
