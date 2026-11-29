package com.tripmate.messaging.web;

import com.tripmate.messaging.application.DirectMessagingService;
import com.tripmate.messaging.application.DirectRealtimeEvent;
import com.tripmate.messaging.application.GroupMessagingService;
import com.tripmate.messaging.application.GroupRealtimeEvent;
import com.tripmate.messaging.infrastructure.GroupConversationRepository;
import com.tripmate.push.api.PushSender;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Pushes a new chat message to its recipients' devices after the message is committed. The app
 * suppresses the banner for the conversation that is already open, so this does not check the
 * websocket presence, which can outlive a backgrounded app.
 */
@Component
public class ChatPushNotifier {
    private static final Logger log = LoggerFactory.getLogger(ChatPushNotifier.class);
    private static final int PREVIEW_LIMIT = 120;

    private final PushSender push;
    private final GroupConversationRepository groups;

    public ChatPushNotifier(PushSender push, GroupConversationRepository groups) {
        this.push = push;
        this.groups = groups;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void direct(DirectRealtimeEvent event) {
        if (!"direct.message.created".equals(event.payload().type())
                || !(event.payload().data() instanceof DirectMessagingService.MessageView m))
            return;
        var recipients =
                List.of(event.lowUserId(), event.highUserId()).stream()
                        .filter(id -> !id.equals(m.sender().id()))
                        .toList();
        send(
                recipients,
                m.sender().displayName(),
                m.body(),
                m.image() != null,
                "direct",
                m.conversationId(),
                m.id());
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void group(GroupRealtimeEvent event) {
        if (!"group.message.created".equals(event.payload().type())
                || !(event.payload().data() instanceof GroupMessagingService.MessageView m)) return;
        var recipients =
                event.recipients().stream().filter(id -> !id.equals(m.sender().id())).toList();
        String title = m.sender().displayName();
        try {
            title =
                    groups.find(event.conversationId(), false)
                            .map(group -> group.name() + " · " + m.sender().displayName())
                            .orElse(title);
        } catch (RuntimeException error) {
            log.debug("Group name unavailable for push of message {}", m.id());
        }
        send(recipients, title, m.body(), m.image() != null, "group", m.conversationId(), m.id());
    }

    private void send(
            List<UUID> recipients,
            String title,
            String body,
            boolean hasImage,
            String kind,
            UUID conversationId,
            UUID messageId) {
        if (recipients.isEmpty()) return;
        push.send(
                recipients,
                new PushSender.Message(
                        "chat",
                        title,
                        preview(body, hasImage),
                        Map.of(
                                "type",
                                "chat.message",
                                "kind",
                                kind,
                                "conversationId",
                                conversationId.toString(),
                                "messageId",
                                messageId.toString())));
    }

    static String preview(String body, boolean hasImage) {
        String text = body == null ? "" : body.strip();
        if (text.isEmpty()) return hasImage ? "Đã gửi một ảnh" : "Tin nhắn mới";
        if (text.codePointCount(0, text.length()) <= PREVIEW_LIMIT) return text;
        return text.substring(0, text.offsetByCodePoints(0, PREVIEW_LIMIT)) + "…";
    }
}
