package com.example.telemetry.repository;

import com.example.telemetry.model.TelemetryEvent;
import org.springframework.context.annotation.Profile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

@Profile("!jsonl")
public interface TelemetryEventJpaRepository extends JpaRepository<TelemetryEvent, String> {

    @Query("SELECT e FROM TelemetryEvent e WHERE e.timestamp >= :start AND e.timestamp < :end ORDER BY e.timestamp DESC")
    List<TelemetryEvent> findByTimestampBetween(@Param("start") Instant start, @Param("end") Instant end);
}
