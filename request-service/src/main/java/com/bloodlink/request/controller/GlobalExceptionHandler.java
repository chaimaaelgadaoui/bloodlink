package com.bloodlink.request.controller;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.Map;

/** Renvoie une erreur JSON lisible (avec le message) pour les 404 / 409. */
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, Object>> gererErreur(ResponseStatusException e, HttpServletRequest req) {
        return ResponseEntity.status(e.getStatusCode()).body(Map.of(
                "timestamp", Instant.now().toString(),
                "status", e.getStatusCode().value(),
                "message", e.getReason() == null ? "" : e.getReason(),
                "path", req.getRequestURI()));
    }
}