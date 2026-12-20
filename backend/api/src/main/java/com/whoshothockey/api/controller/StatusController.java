package com.whoshothockey.api.controller;

import com.whoshothockey.api.dto.StatusDto;
import com.whoshothockey.api.service.StatusService;
import com.whoshothockey.domain.League;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST controller for data freshness.
 */
@RestController
@RequestMapping("/api/status")
@Tag(name = "Status", description = "How current the stored data is")
@RequiredArgsConstructor
public class StatusController {

    private final StatusService statusService;

    @GetMapping
    @Operation(summary = "Get data freshness",
               description = "Returns when the data job last finished syncing a league's current-season stats")
    public ResponseEntity<StatusDto> getStatus(
            @RequestParam(required = false, defaultValue = "NHL") League league) {
        return ResponseEntity.ok(statusService.getStatus(league));
    }
}
