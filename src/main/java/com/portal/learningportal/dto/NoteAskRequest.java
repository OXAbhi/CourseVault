package com.portal.learningportal.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record NoteAskRequest(
        @NotBlank @Size(max = 500) String question
) {
}