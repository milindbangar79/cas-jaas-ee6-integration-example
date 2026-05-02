package com.example.telemetry.repository;

import com.example.telemetry.model.TelemetryEvent;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

@Repository
@Profile("jsonl")
public class JsonFileTelemetryRepository implements TelemetryRepository {

    private final ObjectMapper objectMapper;
    private final Path storageDir;

    // Guards within-JVM concurrent writes; FileLock handles cross-process safety
    private final Object writeLock = new Object();

    public JsonFileTelemetryRepository(
            ObjectMapper objectMapper,
            @Value("${telemetry.storage.path:/data/telemetry}") String storagePath) throws IOException {
        this.objectMapper = objectMapper;
        this.storageDir = Paths.get(storagePath);
        Files.createDirectories(storageDir);
    }

    @Override
    public void save(TelemetryEvent event) {
        Path file = fileForDate(LocalDate.now(ZoneOffset.UTC));
        byte[] line = (serialize(event) + "\n").getBytes(StandardCharsets.UTF_8);
        synchronized (writeLock) {
            try (FileOutputStream fos = new FileOutputStream(file.toFile(), true);
                 FileChannel channel = fos.getChannel();
                 FileLock lock = channel.lock()) {
                channel.write(ByteBuffer.wrap(line));
            } catch (IOException e) {
                throw new UncheckedIOException("Failed to persist telemetry event", e);
            }
        }
    }

    @Override
    public List<TelemetryEvent> findAll() {
        List<TelemetryEvent> results = new ArrayList<>();
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(storageDir, "telemetry-*.jsonl")) {
            for (Path file : stream) {
                results.addAll(readFile(file));
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to list telemetry files", e);
        }
        return results;
    }

    @Override
    public List<TelemetryEvent> findByDate(LocalDate date) {
        Path file = fileForDate(date);
        if (!Files.exists(file)) return List.of();
        return readFile(file);
    }

    private List<TelemetryEvent> readFile(Path file) {
        List<TelemetryEvent> results = new ArrayList<>();
        try (BufferedReader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (!line.isBlank()) {
                    results.add(objectMapper.readValue(line, TelemetryEvent.class));
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to read file: " + file, e);
        }
        return results;
    }

    private String serialize(TelemetryEvent event) {
        try {
            return objectMapper.writeValueAsString(event);
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to serialize telemetry event", e);
        }
    }

    private Path fileForDate(LocalDate date) {
        return storageDir.resolve("telemetry-" + date + ".jsonl");
    }
}
