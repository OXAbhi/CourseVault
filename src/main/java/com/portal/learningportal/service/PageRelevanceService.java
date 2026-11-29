package com.portal.learningportal.service;

import com.portal.learningportal.dto.PdfPageText;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class PageRelevanceService {

    private static final int MIN_PICK = 3;
    private static final int MAX_PICK = 5;
    private static final int MAX_COMBINED_CHARS = 6_000;

    private static final Set<String> STOP_WORDS = Set.of(
            "a", "an", "the", "is", "are", "was", "were", "be", "been", "being",
            "have", "has", "had", "do", "does", "did", "will", "would", "could",
            "should", "may", "might", "must", "shall", "can", "need", "what", "which",
            "who", "whom", "whose", "where", "when", "why", "how", "this", "that",
            "these", "those", "i", "you", "he", "she", "it", "we", "they", "me",
            "him", "her", "us", "them", "my", "your", "our", "their", "in", "on",
            "at", "to", "for", "of", "and", "or", "but", "if", "as", "with", "from",
            "by", "about", "into", "through", "during", "before", "after", "above",
            "below", "between", "under", "over", "not", "no", "yes", "explain", "tell"
    );

    public List<PdfPageText> pickRelevantPages(String question, List<PdfPageText> allPages) {
        if (allPages == null || allPages.isEmpty()) {
            return List.of();
        }
        Set<String> terms = tokenize(question);
        if (terms.isEmpty()) {
            return fallbackPages(allPages);
        }
        List<ScoredPage> scored = new ArrayList<>();
        for (PdfPageText page : allPages) {
            if (page.text() == null || page.text().isBlank()) {
                continue;
            }
            double score = scorePage(terms, page.text().toLowerCase(Locale.ROOT));
            scored.add(new ScoredPage(page, score));
        }
        scored.sort(Comparator.comparingDouble(ScoredPage::score).reversed());
        List<PdfPageText> picked = new ArrayList<>();
        int combined = 0;
        for (ScoredPage sp : scored) {
            if (picked.size() >= MAX_PICK) {
                break;
            }
            if (sp.score() <= 0 && picked.size() >= MIN_PICK) {
                break;
            }
            if (sp.score() <= 0 && !picked.isEmpty()) {
                continue;
            }
            int len = sp.page().text().length();
            if (combined + len > MAX_COMBINED_CHARS && !picked.isEmpty()) {
                break;
            }
            picked.add(sp.page());
            combined += len;
        }
        if (picked.isEmpty()) {
            return fallbackPages(allPages);
        }
        while (picked.size() < MIN_PICK && picked.size() < allPages.size()) {
            for (PdfPageText page : allPages) {
                if (picked.stream().noneMatch(p -> p.pageNumber() == page.pageNumber())) {
                    picked.add(page);
                    if (picked.size() >= MIN_PICK) {
                        break;
                    }
                }
            }
        }
        return picked.stream()
                .sorted(Comparator.comparingInt(PdfPageText::pageNumber))
                .collect(Collectors.toList());
    }

    private static List<PdfPageText> fallbackPages(List<PdfPageText> allPages) {
        List<PdfPageText> nonBlank = allPages.stream()
                .filter(p -> p.text() != null && !p.text().isBlank())
                .toList();
        if (nonBlank.isEmpty()) {
            return allPages.subList(0, Math.min(MAX_PICK, allPages.size()));
        }
        int start = Math.min(2, nonBlank.size() - 1);
        return nonBlank.subList(start, Math.min(start + MAX_PICK, nonBlank.size()));
    }

    private static double scorePage(Set<String> terms, String pageText) {
        if (pageText.isBlank()) {
            return 0;
        }
        Set<String> pageTerms = new HashSet<>(Arrays.asList(pageText.split("\\W+")));
        double score = 0;
        for (String term : terms) {
            if (pageTerms.contains(term)) {
                score += 1;
            } else if (pageText.contains(term)) {
                score += 0.5;
            }
        }
        return score;
    }

    static Set<String> tokenize(String question) {
        if (question == null || question.isBlank()) {
            return Set.of();
        }
        return Arrays.stream(question.toLowerCase(Locale.ROOT).split("\\W+"))
                .filter(t -> t.length() > 1)
                .filter(t -> !STOP_WORDS.contains(t))
                .collect(Collectors.toCollection(HashSet::new));
    }

    private record ScoredPage(PdfPageText page, double score) {
    }
}