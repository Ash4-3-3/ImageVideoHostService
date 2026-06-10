package org.ashwin.saas_streamhost.controller;

import lombok.RequiredArgsConstructor;
import org.ashwin.saas_streamhost.dto.PlanInfo;
import org.ashwin.saas_streamhost.dto.UsageSummary;
import org.ashwin.saas_streamhost.model.Plan;
import org.ashwin.saas_streamhost.model.User;
import org.ashwin.saas_streamhost.service.PlanService;
import org.ashwin.saas_streamhost.service.UsageTrackingService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/plans")
@RequiredArgsConstructor
public class PlanController {

    private final PlanService planService;
    private final UsageTrackingService usageTrackingService;

    @GetMapping
    public ResponseEntity<List<PlanInfo>> listPlans() {
        return ResponseEntity.ok(PlanInfo.allPlans());
    }

    @GetMapping("/current")
    public ResponseEntity<UsageSummary> currentPlan(@AuthenticationPrincipal User user) {
        YearMonth ym = YearMonth.now();
        LocalDateTime from = ym.atDay(1).atStartOfDay();
        LocalDateTime to = ym.atEndOfMonth().atTime(23, 59, 59);
        long storage = planService.getCurrentStorageUsed(user);
        return ResponseEntity.ok(usageTrackingService.getSummary(user, from, to, storage));
    }

    @PutMapping("/upgrade")
    public ResponseEntity<Map<String, String>> upgradePlan(
            @AuthenticationPrincipal User user,
            @RequestParam Plan plan) {
        planService.upgradePlan(user, plan);
        return ResponseEntity.ok(Map.of(
                "message", "Plan updated to " + plan.name(),
                "plan", plan.name()
        ));
    }
}
