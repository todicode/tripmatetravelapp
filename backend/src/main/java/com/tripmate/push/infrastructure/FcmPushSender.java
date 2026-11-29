package com.tripmate.push.infrastructure;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.messaging.AndroidConfig;
import com.google.firebase.messaging.AndroidNotification;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.FirebaseMessagingException;
import com.google.firebase.messaging.MessagingErrorCode;
import com.google.firebase.messaging.MulticastMessage;
import com.google.firebase.messaging.Notification;
import com.tripmate.identity.api.PushDevices;
import com.tripmate.push.api.PushSender;

import jakarta.annotation.PreDestroy;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.FileInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Sends through FCM HTTP v1. Without credentials it logs once and stays disabled. */
@Component
public class FcmPushSender implements PushSender {
    private static final Logger log = LoggerFactory.getLogger(FcmPushSender.class);
    private static final int MULTICAST_LIMIT = 500;

    private final PushDevices devices;
    private final FirebaseMessaging messaging;
    // Token lookup and the FCM call must not delay the REST response that triggered them.
    private final ExecutorService executor =
            Executors.newFixedThreadPool(
                    2,
                    task -> {
                        var thread = new Thread(task, "fcm-push");
                        thread.setDaemon(true);
                        return thread;
                    });

    public FcmPushSender(
            PushDevices devices, @Value("${tripmate.push.credentials-path:}") String path) {
        this.devices = devices;
        this.messaging = connect(path);
    }

    private static FirebaseMessaging connect(String path) {
        if (path == null || path.isBlank()) {
            log.info("Push disabled: FIREBASE_CREDENTIALS_PATH is not set");
            return null;
        }
        try (var credentials = new FileInputStream(path)) {
            var app =
                    FirebaseApp.getApps().isEmpty()
                            ? FirebaseApp.initializeApp(
                                    FirebaseOptions.builder()
                                            .setCredentials(
                                                    GoogleCredentials.fromStream(credentials))
                                            .build())
                            : FirebaseApp.getInstance();
            log.info("Push enabled: Firebase credentials loaded");
            return FirebaseMessaging.getInstance(app);
        } catch (IOException | RuntimeException error) {
            log.warn("Push disabled: cannot load Firebase credentials ({})", error.getMessage());
            return null;
        }
    }

    @Override
    public void send(Collection<UUID> recipients, Message message) {
        if (messaging == null || recipients.isEmpty()) return;
        executor.execute(
                () -> {
                    try {
                        deliver(recipients, message);
                    } catch (RuntimeException error) {
                        log.warn("Push delivery failed: {}", error.getMessage());
                    }
                });
    }

    private void deliver(Collection<UUID> recipients, Message message) {
        var tokens = devices.tokens(recipients);
        var dead = new ArrayList<String>();
        for (int from = 0; from < tokens.size(); from += MULTICAST_LIMIT) {
            var batch = tokens.subList(from, Math.min(tokens.size(), from + MULTICAST_LIMIT));
            try {
                var response = messaging.sendEachForMulticast(build(batch, message));
                var results = response.getResponses();
                for (int i = 0; i < results.size(); i++) {
                    var error = results.get(i).getException();
                    if (error == null) continue;
                    var code = error.getMessagingErrorCode();
                    if (code == MessagingErrorCode.UNREGISTERED
                            || code == MessagingErrorCode.INVALID_ARGUMENT) dead.add(batch.get(i));
                    else log.warn("FCM rejected a message: {}", code);
                }
            } catch (FirebaseMessagingException error) {
                log.warn("FCM request failed: {}", error.getMessagingErrorCode());
            }
        }
        devices.forget(dead);
    }

    private static MulticastMessage build(java.util.List<String> tokens, Message message) {
        return MulticastMessage.builder()
                .addAllTokens(tokens)
                .setNotification(
                        Notification.builder()
                                .setTitle(message.title())
                                .setBody(message.body())
                                .build())
                .putAllData(message.data())
                .setAndroidConfig(
                        AndroidConfig.builder()
                                .setPriority(AndroidConfig.Priority.HIGH)
                                .setNotification(
                                        AndroidNotification.builder()
                                                .setChannelId(message.channel())
                                                .build())
                                .build())
                .build();
    }

    @PreDestroy
    void close() {
        executor.shutdown();
    }
}
