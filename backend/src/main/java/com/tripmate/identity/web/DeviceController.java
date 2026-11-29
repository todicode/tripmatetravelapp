package com.tripmate.identity.web;

import com.tripmate.identity.application.PushDeviceService;
import com.tripmate.identity.security.AuthenticatedUser;
import com.tripmate.shared.web.ApiException;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/users/me/device")
public class DeviceController {
    public record PushTokenRequest(@Size(max = 4096) String fcmToken) {}

    private final PushDeviceService pushDevices;

    public DeviceController(PushDeviceService pushDevices) {
        this.pushDevices = pushDevices;
    }

    @PutMapping(path = "/push-token", consumes = "application/json")
    public ResponseEntity<Void> registerPushToken(@Valid @RequestBody PushTokenRequest request) {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null
                || !(authentication.getPrincipal() instanceof AuthenticatedUser user))
            throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Cần đăng nhập.");
        pushDevices.register(user, request.fcmToken());
        return ResponseEntity.noContent().header("Cache-Control", "private, no-store").build();
    }
}
