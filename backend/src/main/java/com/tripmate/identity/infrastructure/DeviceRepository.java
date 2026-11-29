package com.tripmate.identity.infrastructure;

import com.tripmate.identity.domain.DeviceEntity;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DeviceRepository extends JpaRepository<DeviceEntity, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<DeviceEntity> findByInstallationId(UUID installationId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query(
            "select device from DeviceEntity device left join fetch device.user where device.id ="
                    + " :id")
    Optional<DeviceEntity> findByIdForUpdate(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select device from DeviceEntity device where device.user.id = :userId")
    List<DeviceEntity> findByUserIdForUpdate(@Param("userId") UUID userId);

    @Query(
            "select device.fcmToken from DeviceEntity device where device.user.id in :userIds"
                    + " and device.pushEnabled = true and device.fcmToken is not null")
    List<String> pushTokens(@Param("userIds") Collection<UUID> userIds);

    @Modifying(flushAutomatically = true)
    @Query(
            "update DeviceEntity device set device.fcmToken = null, device.pushEnabled = false"
                    + " where device.fcmToken = :token and device.id <> :deviceId")
    int clearTokenElsewhere(@Param("token") String token, @Param("deviceId") UUID deviceId);

    @Modifying(flushAutomatically = true)
    @Query(
            "update DeviceEntity device set device.fcmToken = null, device.pushEnabled = false"
                    + " where device.fcmToken in :tokens")
    int clearTokens(@Param("tokens") Collection<String> tokens);
}
