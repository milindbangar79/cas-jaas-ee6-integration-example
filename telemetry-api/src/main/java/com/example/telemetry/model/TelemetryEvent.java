package com.example.telemetry.model;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "telemetry_events")
public class TelemetryEvent {

    @Id
    private String id;

    @Column(name = "event_name", nullable = false)
    private String eventName;

    @Column(nullable = false)
    private Instant timestamp;

    @Convert(converter = MetadataConverter.class)
    @Column(columnDefinition = "TEXT")
    private Map<String, Object> metadata;

    public TelemetryEvent() {}

    public TelemetryEvent(String eventName, Instant timestamp, Map<String, Object> metadata) {
        this.id = UUID.randomUUID().toString();
        this.eventName = eventName;
        this.timestamp = timestamp;
        this.metadata = metadata;
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getEventName() { return eventName; }
    public void setEventName(String eventName) { this.eventName = eventName; }

    public Instant getTimestamp() { return timestamp; }
    public void setTimestamp(Instant timestamp) { this.timestamp = timestamp; }

    public Map<String, Object> getMetadata() { return metadata; }
    public void setMetadata(Map<String, Object> metadata) { this.metadata = metadata; }
}
