package com.privacychat.controller;

import com.privacychat.dto.app.AppBootstrapResponse;
import com.privacychat.service.AppBootstrapService;
import java.security.Principal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static com.privacychat.controller.ControllerAuthSupport.requireUserId;

@RestController
@RequestMapping("/api/app")
public class AppController {

    private final AppBootstrapService bootstrapService;

    public AppController(AppBootstrapService bootstrapService) {
        this.bootstrapService = bootstrapService;
    }

    @GetMapping("/bootstrap")
    public AppBootstrapResponse bootstrap(
        Principal principal,
        @RequestParam(name = "radiusKm", required = false) Double radiusKm
    ) {
        return bootstrapService.bootstrap(requireUserId(principal), radiusKm);
    }
}
