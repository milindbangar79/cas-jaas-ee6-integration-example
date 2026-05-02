package com.example.telemetry.repository;

import com.example.telemetry.model.TelemetryEvent;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

@Repository
@Profile("!jsonl")
public class H2TelemetryRepository implements TelemetryRepository {

    private final TelemetryEventJpaRepository jpaRepository;

    public H2TelemetryRepository(TelemetryEventJpaRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    public void save(TelemetryEvent event) {
        jpaRepository.save(event);
    }

    @Override
    public List<TelemetryEvent> findAll() {
        return jpaRepository.findAll();
    }

    @Override
    public List<TelemetryEvent> findByDate(LocalDate date) {
        return jpaRepository.findByTimestampBetween(
                date.atStartOfDay(ZoneOffset.UTC).toInstant(),
                date.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant()
        );
    }
}
