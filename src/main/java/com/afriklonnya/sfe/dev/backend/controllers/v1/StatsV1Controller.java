package com.afriklonnya.sfe.dev.backend.controllers.v1;

import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.afriklonnya.sfe.dev.backend.dtos.stats.StatsResponse;
import com.afriklonnya.sfe.dev.backend.services.v1.StatsV1Service;

@RestController
@RequestMapping("/v1/stats")
@RequiredArgsConstructor
public class StatsV1Controller {

    private final StatsV1Service statsService;

    @GetMapping("")
    public ResponseEntity<StatsResponse> getStats() {
        return ResponseEntity.ok(statsService.getGlobalStats());
    }
}
