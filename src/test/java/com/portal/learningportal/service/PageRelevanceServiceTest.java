package com.portal.learningportal.service;

import com.portal.learningportal.dto.PdfPageText;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PageRelevanceServiceTest {

    private final PageRelevanceService service = new PageRelevanceService();

    @Test
    void pickRelevantPages_prefersPageWithMatchingTerms() {
        List<PdfPageText> pages = List.of(
                new PdfPageText(1, "Table of contents"),
                new PdfPageText(2, "Introduction"),
                new PdfPageText(10, "Nested classes and enums in Java are useful."),
                new PdfPageText(11, "Static nested class does not need outer instance."),
                new PdfPageText(12, "Unrelated topic about JDBC.")
        );
        List<PdfPageText> picked = service.pickRelevantPages("What is a static nested class?", pages);
        assertThat(picked).extracting(PdfPageText::pageNumber).contains(11);
    }

    @Test
    void tokenize_stripsStopWords() {
        assertThat(PageRelevanceService.tokenize("What is an enum?"))
                .contains("enum")
                .doesNotContain("what");
    }
}