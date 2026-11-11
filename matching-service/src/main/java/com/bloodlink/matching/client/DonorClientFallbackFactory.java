package com.bloodlink.matching.client;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class DonorClientFallbackFactory implements FallbackFactory<DonorClient> {

    private static final Logger log = LoggerFactory.getLogger(DonorClientFallbackFactory.class);

    @Override
    public DonorClient create(Throwable cause) {
        return groupes -> {
            log.warn("Circuit breaker : donor-service indisponible ({}). Aucun donneur renvoyé.",
                    cause.getClass().getSimpleName());
            return List.of();
        };
    }
}