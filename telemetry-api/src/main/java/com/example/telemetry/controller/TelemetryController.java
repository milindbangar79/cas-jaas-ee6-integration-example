package com.example.telemetry.controller;

import com.example.telemetry.model.TelemetryEvent;
import com.example.telemetry.repository.TelemetryRepository;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/telemetry")
public class TelemetryController {

    private final TelemetryRepository repository;

    public TelemetryController(TelemetryRepository repository) {
        this.repository = repository;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TelemetryEvent ingest(@RequestBody TelemetryEvent event) {
        if (event.getId() == null) event.setId(UUID.randomUUID().toString());
        if (event.getTimestamp() == null) event.setTimestamp(Instant.now());
        repository.save(event);
        return event;
    }

    @GetMapping
    public List<TelemetryEvent> query(
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        if (date != null) return repository.findByDate(date);
        return repository.findAll();
    }
}
