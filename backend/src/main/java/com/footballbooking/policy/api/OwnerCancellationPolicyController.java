package com.footballbooking.policy.api;

import org.springframework.web.bind.annotation.*;
import com.footballbooking.policy.application.CancellationPolicyService;
import jakarta.validation.Valid;
import io.swagger.v3.oas.annotations.Operation;

@RestController
@RequestMapping("/api/owner/stadiums/{id}/cancellation-policy")
public class OwnerCancellationPolicyController {
    private final CancellationPolicyService service;

    public OwnerCancellationPolicyController(CancellationPolicyService service) { this.service = service; }

    @GetMapping
    @Operation(summary = "Read the stadium's current cancellation policy (Owner only)")
    public CancellationPolicyDocument get(@PathVariable Long id) { return service.getMine(id); }

    @PutMapping
    @Operation(summary = "Append an immutable policy version; existing booking snapshots remain unchanged")
    public CancellationPolicyDocument put(@PathVariable Long id,
            @Valid @RequestBody CancellationPolicyDocument.Update request) { return service.updateMine(id, request); }
}
