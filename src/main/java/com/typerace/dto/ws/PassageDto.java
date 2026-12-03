package com.typerace.dto.ws;

import com.typerace.domain.Passage;
import com.typerace.domain.PassageMode;
import java.util.UUID;

public record PassageDto(
        UUID id,
        String title,
        PassageMode mode,
        String content,
        int length
) {
    public static PassageDto from(Passage passage) {
        return new PassageDto(
                passage.getId(),
                passage.getTitle(),
                passage.getMode(),
                passage.getContent(),
                passage.getContent().length()
        );
    }
}
