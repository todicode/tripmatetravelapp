package com.tripmate.trips.application;

import com.tripmate.media.domain.ObjectStorage;
import com.tripmate.trips.infrastructure.ZiomapClient;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

/** Keeps one copy of each place photo on R2 so the paid photo lookup runs once per place. */
@Service
public class PlacePhotoService {
    private static final Logger log = LoggerFactory.getLogger(PlacePhotoService.class);
    private static final int MAX_BYTES = 3_000_000;

    private final ObjectStorage storage;
    private final ZiomapClient ziomap;
    private final HttpClient http =
            HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(5))
                    .followRedirects(HttpClient.Redirect.NORMAL)
                    .build();

    public PlacePhotoService(ObjectStorage storage, ZiomapClient ziomap) {
        this.storage = storage;
        this.ziomap = ziomap;
    }

    private static String key(UUID placeId) {
        return "places/" + placeId + ".jpg";
    }

    public Optional<byte[]> read(UUID placeId) {
        try (var in = storage.open(key(placeId))) {
            return Optional.of(in.readAllBytes());
        } catch (java.io.IOException | RuntimeException e) {
            return Optional.empty(); // not cached (or storage unavailable)
        }
    }

    /** True when the photo is on R2 afterwards; only calls ZIOMAP when it is not there yet. */
    public boolean ensureCached(UUID placeId, String photoName) {
        if (read(placeId).isPresent()) return true;
        try {
            var uri = ziomap.photoUri(photoName, 800);
            if (uri.isEmpty() || !uri.get().startsWith("https://")) return false;
            var response =
                    http.send(
                            HttpRequest.newBuilder(URI.create(uri.get()))
                                    .timeout(Duration.ofSeconds(10))
                                    .GET()
                                    .build(),
                            HttpResponse.BodyHandlers.ofByteArray());
            var type = response.headers().firstValue("Content-Type").orElse("");
            var body = response.body();
            if (response.statusCode() != 200
                    || !type.startsWith("image/")
                    || body.length == 0
                    || body.length > MAX_BYTES) return false;
            storage.put(key(placeId), body);
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        } catch (java.io.IOException | RuntimeException e) {
            log.warn("Could not cache place photo: {}", e.getMessage());
            return false;
        }
    }
}
