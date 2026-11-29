package com.portal.learningportal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(
        name = "resource_pdf_pages",
        uniqueConstraints = @UniqueConstraint(
                name = "uq_resource_pdf_pages_resource_page",
                columnNames = {"resource_id", "page_number"}
        ),
        indexes = @Index(name = "idx_resource_pdf_pages_resource_id", columnList = "resource_id")
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ResourcePdfPage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "resource_id", nullable = false)
    private Resource resource;

    @Column(name = "page_number", nullable = false)
    private int pageNumber;

    @Column(columnDefinition = "TEXT", nullable = false)
    private String text;

    @Column(name = "source_public_id", nullable = false, length = 255)
    private String sourcePublicId;
}