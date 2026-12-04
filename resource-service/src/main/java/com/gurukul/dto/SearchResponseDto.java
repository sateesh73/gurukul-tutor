package com.gurukul.dto;

import java.util.List;

public record SearchResponseDto(
        String query,
        String engine,
        List<SearchHitDto> hits
) {
}
