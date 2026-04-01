package com.privacychat.controller;

import com.privacychat.dto.admin.ActivityResponse;
import com.privacychat.dto.admin.AdminStatsResponse;
import com.privacychat.service.AdminService;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final AdminService adminService;

    public AdminController(AdminService adminService) {
        this.adminService = adminService;
    }

    @GetMapping("/stats")
    public AdminStatsResponse stats() {
        return adminService.stats();
    }

    @GetMapping("/activity")
    public List<ActivityResponse> activity(@RequestParam(name = "limit", defaultValue = "50") int limit) {
        return adminService.activityFeed(limit);
    }
}
