package com.tripmate.trips.application;

import com.tripmate.trips.infrastructure.*;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.*;

@Service
public class PlaceSearchService {
    private final PhotonClient photon;
    private final ZiomapClient ziomap;
    private final TripRepository trips;
    private final TripService access;
    private final TransactionTemplate transactions;

    public PlaceSearchService(
            PhotonClient photon,
            ZiomapClient ziomap,
            TripRepository trips,
            TripService access,
            org.springframework.transaction.PlatformTransactionManager manager) {
        this.photon = photon;
        this.ziomap = ziomap;
        this.trips = trips;
        this.access = access;
        this.transactions = new TransactionTemplate(manager);
    }

    public Map<String, Object> search(String code, String query, int limit, String cursor) {
        access.actor();
        TripRules.text(query, 200);
        if (limit < 1 || limit > 20 || cursor != null)
            throw TripRules.invalid("Tìm kiếm hỗ trợ tối đa 20 kết quả, không có cursor.");
        var city =
                trips.cities().stream()
                        .filter(c -> c.code().equals(code))
                        .findFirst()
                        .orElseThrow(() -> TripRules.invalid("Điểm đến chưa được hỗ trợ."));
        // No database transaction is held during the network request.
        var rich = richSearch(query, city, limit);
        var found =
                rich != null
                        ? rich.stream().map(ZiomapClient.Found::snapshot).toList()
                        : photon.search(query, city.latitude(), city.longitude(), limit);
        return transactions.execute(
                tx -> {
                    var items = new ArrayList<Map<String, Object>>();
                    for (int index = 0; index < found.size(); index++) {
                        var snapshot = found.get(index);
                        var extra = rich == null ? null : rich.get(index);
                        var result = new LinkedHashMap<String, Object>();
                        result.put("id", trips.savePlace(snapshot));
                        result.put("provider", snapshot.provider());
                        result.put("providerPlaceId", snapshot.providerPlaceId());
                        result.put("cityCode", code);
                        result.put("displayName", snapshot.name());
                        result.put("formattedAddress", snapshot.address());
                        result.put(
                                "coordinates",
                                Map.of("latitude", snapshot.lat(), "longitude", snapshot.lng()));
                        result.put("rating", extra == null ? null : extra.rating());
                        result.put("ratingCount", extra == null ? null : extra.ratingCount());
                        result.put("photoName", extra == null ? null : extra.photoName());
                        result.put("openingHours", null);
                        result.put("availability", "AVAILABLE");
                        result.put(
                                "attributions",
                                extra != null
                                        ? List.of(Map.of("text", "Google Maps"))
                                        : List.of(
                                                Map.of(
                                                        "text",
                                                        "© OpenStreetMap contributors",
                                                        "url",
                                                        "https://www.openstreetmap.org/copyright")));
                        items.add(result);
                    }
                    return Map.of("items", items, "pageInfo", new TripModels.PageInfo(null, false));
                });
    }

    private List<ZiomapClient.Found> richSearch(String query, TripModels.City city, int limit) {
        if (!ziomap.enabled()) return null;
        try {
            var items = ziomap.search(query, city.latitude(), city.longitude(), limit);
            return items.isEmpty() ? null : items;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        } catch (java.io.IOException | RuntimeException e) {
            return null; // falls back to OpenStreetMap
        }
    }

    /** Temporary image link for a place photo; only called when a place detail is opened. */
    public Map<String, Object> photo(String name, int width) {
        access.actor();
        if (!ziomap.enabled() || !name.matches("places/[^/\s]+/photos/[^/\s]+"))
            throw TripRules.invalid("Ảnh không khả dụng.");
        try {
            var uri = ziomap.photoUri(name, Math.max(100, Math.min(width, 1200)));
            return Map.of("photoUri", uri.orElseThrow(() -> TripRules.invalid("Ảnh không khả dụng.")));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw TripRules.invalid("Ảnh không khả dụng.");
        } catch (java.io.IOException e) {
            throw TripRules.invalid("Ảnh không khả dụng.");
        }
    }
}
