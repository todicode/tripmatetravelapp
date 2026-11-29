package com.tripmate.social.application;

import java.util.UUID;

/** Captured in the transaction; the push is sent only after it commits. */
public record FriendPushEvent(UUID recipientId, Kind kind, String actorName, UUID requestId) {
    public enum Kind {
        REQUEST,
        ACCEPTED
    }
}
