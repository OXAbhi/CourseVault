package com.portal.learningportal.repository;

import com.portal.learningportal.entity.ResourcePdfPage;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ResourcePdfPageRepository extends JpaRepository<ResourcePdfPage, Long> {

    List<ResourcePdfPage> findByResourceIdOrderByPageNumberAsc(Long resourceId);

    void deleteByResourceId(Long resourceId);

    boolean existsByResourceId(Long resourceId);
}