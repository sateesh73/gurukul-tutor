package com.gurukul.dto;

public record CodeRunResultDto(
        String status,
        String stdout,
        String stderr,
        String compileOutput,
        String timeSeconds,
        Integer memoryKb,
        Boolean passed
) {
}
