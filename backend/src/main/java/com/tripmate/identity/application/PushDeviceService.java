package com.tripmate.identity.application;

import com.tripmate.identity.api.PushDevices;
import com.tripmate.identity.infrastructure.DeviceRepository;
import com.tripmate.identity.security.AuthenticatedUser;
import com.tripmate.shared.web.ApiException;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

@Service
public class PushDeviceService implements PushDevices {
    private final DeviceRepository devices;

    public PushDeviceService(DeviceRepository devices) {
        this.devices = devices;
    }

    /** A null or blank token turns push off for the calling device. */
    @Transactional
    public void register(AuthenticatedUser caller, String fcmToken) {
        var device =
                devices.findByIdForUpdate(caller.deviceId())
                        .filter(
                                found ->
                                        found.getUser() != null
                                                && found.getUser().getId().equals(caller.userId())
                                                && found.getBindingVersion()
                                                        == caller.bindingVersion())
                        .orElseThrow(
                                () ->
                                        new ApiException(
                                                HttpStatus.UNAUTHORIZED,
                                                "UNAUTHORIZED",
                                                "Phiên đăng nhập không hợp lệ."));
        String token = fcmToken == null || fcmToken.isBlank() ? null : fcmToken.trim();
        // fcm_token is unique; a reinstall or account switch can leave it on an older row.
        if (token != null) devices.clearTokenElsewhere(token, device.getId());
        device.registerPush(token);
        devices.save(device);
    }

    @Override
    @Transactional(readOnly = true)
    public List<String> tokens(Collection<UUID> userIds) {
        return userIds.isEmpty() ? List.of() : devices.pushTokens(userIds);
    }

    @Override
    @Transactional
    public void forget(Collection<String> tokens) {
        if (!tokens.isEmpty()) devices.clearTokens(tokens);
    }
}
