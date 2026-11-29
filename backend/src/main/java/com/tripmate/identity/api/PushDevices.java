package com.tripmate.identity.api;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

/** Push-capable devices of users, without exposing device entities to other modules. */
public interface PushDevices {
    /** Current FCM tokens of devices bound to the users that opted in to push. */
    List<String> tokens(Collection<UUID> userIds);

    /** Drops tokens that FCM reported as no longer deliverable. */
    void forget(Collection<String> tokens);
}
