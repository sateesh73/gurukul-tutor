package com.gurukul.web;

import com.gurukul.sandbox.CourseSandboxService;
import com.gurukul.sandbox.CourseSandboxService.CodeLanguageDto;
import com.gurukul.sandbox.CourseSandboxService.CodeRunRequest;
import com.gurukul.sandbox.CourseSandboxService.CodeRunResultDto;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/courses/sandbox")
@RequiredArgsConstructor
public class CourseSandboxController {

    private final CourseSandboxService sandboxService;

    @GetMapping("/languages")
    public List<CodeLanguageDto> listLanguages() {
        return sandboxService.listLanguages();
    }

    @PostMapping("/run")
    public CodeRunResultDto runCode(@Valid @RequestBody CodeRunRequest request) {
        return sandboxService.runCode(request);
    }
}
