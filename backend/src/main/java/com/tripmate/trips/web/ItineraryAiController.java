package com.tripmate.trips.web;

import com.tripmate.trips.application.ItineraryAiService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/ai")
public class ItineraryAiController {
    public record DraftBody(
            @NotBlank @Size(max = 32) String cityCode,
            @Min(1) @Max(30) int durationDays,
            @Size(max = 1000) String notes,
            @Size(max = 10) List<@Size(max = 40) String> preferences) {}

    private final ItineraryAiService ai;

    public ItineraryAiController(ItineraryAiService ai) {
        this.ai = ai;
    }

    @PostMapping(value = "/itinerary-draft", consumes = "application/json")
    public ResponseEntity<?> draft(@Valid @RequestBody DraftBody b, HttpServletRequest r) {
        return TripController.response(
                ai.draft(
                        new ItineraryAiService.Request(
                                b.cityCode(), b.durationDays(), b.notes(), b.preferences())),
                r,
                200);
    }
}
