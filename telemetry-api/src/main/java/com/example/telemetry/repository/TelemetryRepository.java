package com.example.telemetry.repository;

import com.example.telemetry.model.TelemetryEvent;

import java.time.LocalDate;
import java.util.List;

public interface TelemetryRepository {
    void save(TelemetryEvent event);
    List<TelemetryEvent> findAll();
    List<TelemetryEvent> findByDate(LocalDate date);
}
