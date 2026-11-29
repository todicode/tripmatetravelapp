package com.tripmate.social.web;

import com.tripmate.push.api.PushSender;
import com.tripmate.social.application.FriendPushEvent;

import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.List;
import java.util.Map;

@Component
public class FriendPushNotifier {
    private final PushSender push;

    public FriendPushNotifier(PushSender push) {
        this.push = push;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void notify(FriendPushEvent event) {
        boolean request = event.kind() == FriendPushEvent.Kind.REQUEST;
        push.send(
                List.of(event.recipientId()),
                new PushSender.Message(
                        "social",
                        request ? "Lời mời kết bạn" : "Đã trở thành bạn bè",
                        request
                                ? event.actorName() + " đã gửi cho bạn lời mời kết bạn"
                                : event.actorName() + " đã chấp nhận lời mời kết bạn của bạn",
                        Map.of(
                                "type",
                                request ? "friend.request" : "friend.accepted",
                                "requestId",
                                event.requestId().toString())));
    }
}
