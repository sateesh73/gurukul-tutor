package com.gurukul.web;

import com.gurukul.dto.CodeLanguageDto;
import com.gurukul.dto.CodeRunRequest;
import com.gurukul.dto.CodeRunResultDto;
import com.gurukul.sandbox.CodeSandboxService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/sandbox")
@RequiredArgsConstructor
public class SandboxController {

    private final CodeSandboxService sandboxService;

    @GetMapping("/languages")
    public List<CodeLanguageDto> listLanguages() {
        return sandboxService.listLanguages();
    }

    @PostMapping("/run")
    public CodeRunResultDto runCode(@Valid @RequestBody CodeRunRequest request) {
        return sandboxService.runCode(request);
    }
}
