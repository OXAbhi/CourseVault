package com.portal.learningportal.repository;

import com.portal.learningportal.entity.NoteAskLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;

public interface NoteAskLogRepository extends JpaRepository<NoteAskLog, Long> {

    long countByStudentIdAndCreatedAtAfter(Long studentId, Instant since);
}