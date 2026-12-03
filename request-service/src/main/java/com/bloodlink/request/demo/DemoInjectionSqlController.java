package com.bloodlink.request.demo;

import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * DEMONSTRATION SCRUM-105 - NE JAMAIS FUSIONNER.
 * Requete SQL construite par concatenation d'une entree utilisateur (injection SQL volontaire),
 * pour prouver que la barriere SAST bloque la pull request.
 */
@RestController
@RequestMapping("/api/demo")
public class DemoInjectionSqlController {

    private final JdbcTemplate jdbcTemplate;

    public DemoInjectionSqlController(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @GetMapping("/recherche")
    public List<Map<String, Object>> rechercher(@RequestParam String groupe) {
        String sql = "SELECT id, groupe_sanguin, statut FROM demande_don WHERE groupe_sanguin = '" + groupe + "'";
        return jdbcTemplate.queryForList(sql);
    }
}