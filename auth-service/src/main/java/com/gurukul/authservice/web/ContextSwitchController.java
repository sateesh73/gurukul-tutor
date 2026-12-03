package com.gurukul.authservice.web;

import com.gurukul.authservice.dto.ContextSwitchRequest;
import com.gurukul.authservice.dto.ContextSwitchResponse;
import com.gurukul.authservice.security.ContextSwitchService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth/context-switch")
@RequiredArgsConstructor
public class ContextSwitchController {

    private final ContextSwitchService contextSwitchService;

    @GetMapping
    public ResponseEntity<ContextSwitchResponse> currentContext() {
        return ResponseEntity.ok(contextSwitchService.getCurrentContext());
    }

    @PostMapping
    public ResponseEntity<ContextSwitchResponse> switchContext(@Valid @RequestBody ContextSwitchRequest request) {
        return ResponseEntity.ok(contextSwitchService.switchContext(request.companyId(), request.targetAccess()));
    }

    @DeleteMapping
    public ResponseEntity<ContextSwitchResponse> resetContext() {
        Long homeCompanyId = contextSwitchService.getHomeCompanyId();
        return ResponseEntity.ok(contextSwitchService.switchContext(homeCompanyId, null));
    }
}
