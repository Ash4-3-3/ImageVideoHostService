package org.ashwin.saas_streamhost.controller;

import lombok.RequiredArgsConstructor;
import org.ashwin.saas_streamhost.dto.UsageSummary;
import org.ashwin.saas_streamhost.model.User;
import org.ashwin.saas_streamhost.service.PlanService;
import org.ashwin.saas_streamhost.service.UsageTrackingService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;

@RestController
@RequestMapping("/api/usage")
@RequiredArgsConstructor
public class UsageController {

    private final UsageTrackingService usageTrackingService;
    private final PlanService planService;

    @GetMapping("/summary")
    public ResponseEntity<UsageSummary> getSummary(
            @AuthenticationPrincipal User user,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to) {

        LocalDateTime start;
        LocalDateTime end;

        if (from != null && to != null) {
            start = LocalDate.parse(from).atStartOfDay();
            end = LocalDate.parse(to).atTime(23, 59, 59);
        } else {
            YearMonth ym = YearMonth.now();
            start = ym.atDay(1).atStartOfDay();
            end = ym.atEndOfMonth().atTime(23, 59, 59);
        }

        long storage = planService.getCurrentStorageUsed(user);
        return ResponseEntity.ok(usageTrackingService.getSummary(user, start, end, storage));
    }
}
