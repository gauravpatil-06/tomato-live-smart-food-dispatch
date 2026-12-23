package com.tomato.controller;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.bson.Document;
import org.springframework.core.env.Environment;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/health")
@Tag(name = "Health", description = "Service and database health check")
public class HealthController
{
    private final MongoTemplate mongoTemplate;
    private final Environment environment;

    public HealthController(MongoTemplate mongoTemplate, Environment environment)
    {
        this.mongoTemplate = mongoTemplate;
        this.environment = environment;
    }

    @GetMapping
    @Operation(summary = "Check API and MongoDB connectivity health without exposing secrets")
    public ResponseEntity<Map<String, Object>> health()
    {
        boolean dbUp = false;
        String dbName = "unknown";
        try
        {
            dbName = mongoTemplate.getDb().getName();
            Document ping = mongoTemplate.getDb().runCommand(new Document("ping", 1));
            Object ok = ping != null ? ping.get("ok") : null;
            dbUp = ok instanceof Number number && number.doubleValue() == 1.0;
        }
        catch (Exception ex)
        {
            dbUp = false;
        }

        String[] profiles = environment.getActiveProfiles();
        String activeProfile = profiles.length > 0 ? String.join(",", profiles) : "default";

        Map<String, Object> database = new LinkedHashMap<>();
        database.put("status", dbUp ? "UP" : "DOWN");
        database.put("name", dbName);

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("status", dbUp ? "UP" : "DEGRADED");
        body.put("service", "tomato-live");
        body.put("environment", activeProfile);
        body.put("database", database);
        body.put("timestamp", Instant.now().toString());

        HttpStatus httpStatus = dbUp ? HttpStatus.OK : HttpStatus.SERVICE_UNAVAILABLE;
        return ResponseEntity.status(httpStatus).body(body);
    }
}
