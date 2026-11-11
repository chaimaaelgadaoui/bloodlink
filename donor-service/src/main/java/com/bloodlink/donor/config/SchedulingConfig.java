package com.bloodlink.donor.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Active les taches planifiees (@Scheduled) du donor-service [SCRUM-72]. */
@Configuration
@EnableScheduling
public class SchedulingConfig {
}