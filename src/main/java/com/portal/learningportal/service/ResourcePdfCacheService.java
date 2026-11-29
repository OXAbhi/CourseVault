package com.portal.learningportal.service;

import com.portal.learningportal.dto.PdfPageText;
import com.portal.learningportal.entity.Resource;
import com.portal.learningportal.entity.ResourcePdfPage;
import com.portal.learningportal.exception.BadRequestException;
import com.portal.learningportal.exception.UnprocessableEntityException;
import com.portal.learningportal.repository.ResourcePdfPageRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;

import java.util.List;

@Service
public class ResourcePdfCacheService {

    private final ResourcePdfPageRepository resourcePdfPageRepository;
    private final PdfTextExtractorService pdfTextExtractorService;

    public ResourcePdfCacheService(
            ResourcePdfPageRepository resourcePdfPageRepository,
            PdfTextExtractorService pdfTextExtractorService
    ) {
        this.resourcePdfPageRepository = resourcePdfPageRepository;
        this.pdfTextExtractorService = pdfTextExtractorService;
    }

    @Transactional
    public List<PdfPageText> ensurePages(Resource resource) {
        String publicId = resource.getPublicId();
        List<ResourcePdfPage> cached = resourcePdfPageRepository.findByResourceIdOrderByPageNumberAsc(resource.getId());
        if (!cached.isEmpty() && publicId.equals(cached.get(0).getSourcePublicId())) {
            return cached.stream()
                    .map(p -> new PdfPageText(p.getPageNumber(), p.getText()))
                    .toList();
        }
        byte[] pdfBytes = downloadPdf(resource.getSecureUrl());
        List<PdfPageText> extracted = pdfTextExtractorService.extractByPage(pdfBytes);
        long readableChars = extracted.stream().mapToLong(p -> p.text() == null ? 0 : p.text().length()).sum();
        if (readableChars < PdfTextExtractorService.MIN_CHARS) {
            throw new UnprocessableEntityException("Not enough content in this file");
        }
        resourcePdfPageRepository.deleteByResourceId(resource.getId());
        for (PdfPageText page : extracted) {
            resourcePdfPageRepository.save(ResourcePdfPage.builder()
                    .resource(resource)
                    .pageNumber(page.pageNumber())
                    .text(page.text() == null ? "" : page.text())
                    .sourcePublicId(publicId)
                    .build());
        }
        return extracted;
    }

    @Transactional
    public void invalidate(Long resourceId) {
        resourcePdfPageRepository.deleteByResourceId(resourceId);
    }

    private static byte[] downloadPdf(String secureUrl) {
        byte[] pdfBytes = RestClient.create()
                .get()
                .uri(secureUrl)
                .retrieve()
                .body(byte[].class);
        if (pdfBytes == null || pdfBytes.length == 0) {
            throw new BadRequestException("Could not download PDF from storage.");
        }
        return pdfBytes;
    }
}