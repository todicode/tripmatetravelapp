package com.tripmate.trips.web;

import com.tripmate.trips.application.PlaceSearchService;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/places")
public class PlaceSearchController {
    private final PlaceSearchService places;
    private final com.tripmate.trips.application.PlacePhotoService photos;

    public PlaceSearchController(
            PlaceSearchService places, com.tripmate.trips.application.PlacePhotoService photos) {
        this.places = places;
        this.photos = photos;
    }

    @GetMapping("/search")
    public ResponseEntity<?> search(
            @RequestParam String cityCode,
            @RequestParam String q,
            @RequestParam(defaultValue = "5") int limit,
            @RequestParam(required = false) String cursor,
            HttpServletRequest request) {
        return TripController.response(places.search(cityCode, q, limit, cursor), request, 200);
    }

    @GetMapping("/photo")
    public ResponseEntity<?> photo(
            @RequestParam String name,
            @RequestParam(defaultValue = "600") int width,
            HttpServletRequest request) {
        return TripController.response(places.photo(name, width), request, 200);
    }

    /** Public by design: the place id is an unguessable UUID and the image is a public photo. */
    @GetMapping("/{id}/photo")
    public ResponseEntity<byte[]> cachedPhoto(@PathVariable java.util.UUID id) {
        return photos.read(id)
                .map(
                        bytes ->
                                ResponseEntity.ok()
                                        .contentType(org.springframework.http.MediaType.IMAGE_JPEG)
                                        .header("Cache-Control", "public, max-age=604800")
                                        .body(bytes))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
