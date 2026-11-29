package com.tripmate.social.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.tripmate.push.api.PushSender;
import com.tripmate.social.application.FriendPushEvent;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.UUID;

class FriendPushNotifierTest {
    private final PushSender push = mock(PushSender.class);
    private final FriendPushNotifier notifier = new FriendPushNotifier(push);

    @Test
    void requestAndAcceptanceUseDistinctTypesOnTheSocialChannel() {
        var recipient = UUID.randomUUID();
        var request = UUID.randomUUID();
        notifier.notify(
                new FriendPushEvent(recipient, FriendPushEvent.Kind.REQUEST, "An", request));
        notifier.notify(
                new FriendPushEvent(recipient, FriendPushEvent.Kind.ACCEPTED, "Bình", request));

        var sent = ArgumentCaptor.forClass(PushSender.Message.class);
        verify(push, org.mockito.Mockito.times(2))
                .send(org.mockito.ArgumentMatchers.eq(List.of(recipient)), sent.capture());
        var first = sent.getAllValues().get(0);
        var second = sent.getAllValues().get(1);
        assertEquals("social", first.channel());
        assertEquals("friend.request", first.data().get("type"));
        assertEquals("friend.accepted", second.data().get("type"));
        assertEquals(request.toString(), second.data().get("requestId"));
    }
}
