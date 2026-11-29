package com.portal.learningportal.dto;

import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.List;

@Getter
@Builder
public class NoteAskResponse {

    private final String answer;
    private final List<Integer> sourcePages;
    private final Long resourceId;
    private final Instant askedAt;
}