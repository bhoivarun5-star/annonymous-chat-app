package com.privacychat.controller;

import com.privacychat.dto.nearby.NearbyUserResponse;
import com.privacychat.service.NearbyService;
import java.security.Principal;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static com.privacychat.controller.ControllerAuthSupport.requireUserId;

@RestController
@RequestMapping("/api/nearby")
public class NearbyController {

    private final NearbyService nearbyService;

    public NearbyController(NearbyService nearbyService) {
        this.nearbyService = nearbyService;
    }

    @GetMapping
    public List<NearbyUserResponse> listNearby(
        Principal principal,
        @RequestParam(name = "radiusKm", required = false) Double radiusKm
    ) {
        return nearbyService.findNearby(requireUserId(principal), radiusKm);
    }
}
