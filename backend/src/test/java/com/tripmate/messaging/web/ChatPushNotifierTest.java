package com.tripmate.messaging.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.tripmate.messaging.application.DirectMessagingService.MessageView;
import com.tripmate.messaging.application.DirectMessagingService.UserSummary;
import com.tripmate.messaging.application.DirectRealtimeEvent;
import com.tripmate.messaging.infrastructure.GroupConversationRepository;
import com.tripmate.push.api.PushSender;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

class ChatPushNotifierTest {
    private final PushSender push = mock(PushSender.class);
    private final ChatPushNotifier notifier =
            new ChatPushNotifier(push, mock(GroupConversationRepository.class));
    private final UUID low = UUID.fromString("00000000-0000-4000-8000-000000000001");
    private final UUID high = UUID.fromString("ffffffff-ffff-4fff-8fff-ffffffffffff");

    @Test
    void directMessageNotifiesOnlyTheOtherParticipant() {
        var conversation = UUID.randomUUID();
        var message = message(conversation, low, "Xin chào");
        notifier.direct(DirectRealtimeEvent.message(low, high, message));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<UUID>> recipients = ArgumentCaptor.forClass(List.class);
        var sent = ArgumentCaptor.forClass(PushSender.Message.class);
        verify(push).send(recipients.capture(), sent.capture());
        assertEquals(List.of(high), recipients.getValue());
        assertEquals("An", sent.getValue().title());
        assertEquals("Xin chào", sent.getValue().body());
        assertEquals(conversation.toString(), sent.getValue().data().get("conversationId"));
        assertEquals("direct", sent.getValue().data().get("kind"));
    }

    @Test
    void readReceiptsDoNotPush() {
        notifier.direct(DirectRealtimeEvent.read(low, high, UUID.randomUUID(), low, 3));
        verify(push, never()).send(anyCollection(), any());
    }

    @Test
    void previewHandlesImagesBlankTextAndLongText() {
        assertEquals("Đã gửi một ảnh", ChatPushNotifier.preview("  ", true));
        assertEquals("Tin nhắn mới", ChatPushNotifier.preview(null, false));
        String preview = ChatPushNotifier.preview("😀".repeat(300), false);
        assertEquals(121, preview.codePointCount(0, preview.length()));
    }

    private static MessageView message(UUID conversation, UUID sender, String body) {
        return new MessageView(
                UUID.randomUUID(),
                conversation,
                "1",
                new UserSummary(sender, "An", null),
                UUID.randomUUID(),
                body,
                Instant.now());
    }
}
