package com.bloodlink.donor.controller;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/donors")
public class DonorController {

    @Value("${server.port}")
    private String port;

    @GetMapping("/ping")
    public Map<String, String> ping() {
        return Map.of(
                "service", "donor-service",
                "port", port,
                "message", "La requête est bien arrivée jusqu'au donor-service");
    }
}