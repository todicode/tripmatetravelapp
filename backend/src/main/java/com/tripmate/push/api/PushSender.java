package com.tripmate.push.api;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;

/** Best-effort push delivery. Failures never reach the caller. */
public interface PushSender {
    void send(Collection<UUID> recipients, Message message);

    /** {@code channel} is the Android notification channel id the app creates. */
    record Message(String channel, String title, String body, Map<String, String> data) {}
}
