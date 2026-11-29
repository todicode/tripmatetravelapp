package com.tripmate.trips.infrastructure;

import com.tripmate.trips.application.TripModels.Snapshot;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import tools.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Google-Places-compatible search through ZIOMAP. Disabled while ZIOMAP_API_KEY is empty. */
@Component
public class ZiomapClient {
    public record Found(
            Snapshot snapshot, Double rating, Integer ratingCount, String photoName) {}

    private static final String FIELDS =
            "places.id,places.displayName,places.formattedAddress,places.location,"
                    + "places.rating,places.userRatingCount,places.photos";

    private final HttpClient http =
            HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
    private final ObjectMapper json;
    private final String base;
    private final String key;

    public ZiomapClient(
            ObjectMapper json,
            @Value("${tripmate.places.ziomap-url:https://ziomap-api.socibi.com}") String base,
            @Value("${tripmate.places.ziomap-api-key:}") String key) {
        this.json = json;
        this.base = base.endsWith("/") ? base.substring(0, base.length() - 1) : base;
        this.key = key == null ? "" : key.trim();
    }

    public boolean enabled() {
        return !key.isEmpty();
    }

    public List<Found> search(String query, Double lat, Double lng, int limit)
            throws java.io.IOException, InterruptedException {
        var url =
                new StringBuilder(base + "/api/place/text-search?query=")
                        .append(enc(query))
                        .append("&languageCode=vi&regionCode=vn&maxResultCount=")
                        .append(limit)
                        .append("&fieldMask=")
                        .append(enc(FIELDS));
        if (lat != null && lng != null)
            url.append("&locationBias=")
                    .append(
                            enc(
                                    "{\"center\":{\"lat\":%s,\"lng\":%s},\"radius\":20000}"
                                            .formatted(lat, lng)));
        var body = get(url.toString());
        var items = new ArrayList<Found>();
        for (var p : json.readTree(body).path("places")) {
            var location = p.path("location");
            var name = p.path("displayName").path("text").asText("");
            if (name.isBlank() || !p.hasNonNull("id") || !location.hasNonNull("latitude"))
                continue;
            var photos = p.path("photos");
            items.add(
                    new Found(
                            new Snapshot(
                                    name,
                                    "GOOGLE",
                                    p.path("id").asText(),
                                    location.path("latitude").asDouble(),
                                    location.path("longitude").asDouble(),
                                    p.path("formattedAddress").asText("")),
                            p.hasNonNull("rating") ? p.path("rating").asDouble() : null,
                            p.hasNonNull("userRatingCount")
                                    ? p.path("userRatingCount").asInt()
                                    : null,
                            photos.size() > 0 ? photos.get(0).path("name").asText(null) : null));
        }
        return items;
    }

    /** Temporary image URL for a photo name returned by {@link #search}; costs credits. */
    public Optional<String> photoUri(String photoName, int width)
            throws java.io.IOException, InterruptedException {
        var body =
                get(
                        base
                                + "/api/place/photos?name="
                                + enc(photoName)
                                + "&maxWidthPx="
                                + width);
        var uri = json.readTree(body).path("photoUri").asText("");
        return uri.isBlank() ? Optional.empty() : Optional.of(uri);
    }

    private String get(String url) throws java.io.IOException, InterruptedException {
        var request =
                HttpRequest.newBuilder(URI.create(url))
                        .timeout(Duration.ofSeconds(10))
                        .header("x-api-key", key)
                        .GET()
                        .build();
        var response = http.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200)
            throw new java.io.IOException("ZIOMAP status " + response.statusCode());
        return response.body();
    }

    private static String enc(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
