package com.bloodlink.loyalty;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.ResultSet;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Critère d'acceptation SCRUM-56 : les tables des 4 entités sont créées au démarrage (+ don_credite SCRUM-81, + evenement_sortant SCRUM-83). */
@SpringBootTest
class SchemaCreationTest {

    @Autowired
    private DataSource dataSource;

    @Test
    void lesTablesSontCreees() throws Exception {
        Set<String> tables = new HashSet<>();
        try (Connection c = dataSource.getConnection();
             ResultSet rs = c.getMetaData().getTables(null, "PUBLIC", "%", new String[]{"TABLE"})) {
            while (rs.next()) {
                tables.add(rs.getString("TABLE_NAME").toLowerCase());
            }
        }
        assertEquals(Set.of("points_donneur", "partenaire", "recompense", "echange_recompense", "don_credite", "evenement_sortant"), tables);
    }

    @Test
    void lesClesEtrangeresAttenduesExistentEtAucuneVersDonneur() throws Exception {
        Set<String> fks = new HashSet<>();
        try (Connection c = dataSource.getConnection()) {
            for (String table : new String[]{"POINTS_DONNEUR", "PARTENAIRE", "RECOMPENSE", "ECHANGE_RECOMPENSE"}) {
                try (ResultSet rs = c.getMetaData().getImportedKeys(null, null, table)) {
                    while (rs.next()) {
                        fks.add(rs.getString("FKTABLE_NAME").toLowerCase() + "." + rs.getString("FKCOLUMN_NAME").toLowerCase()
                                + "->" + rs.getString("PKTABLE_NAME").toLowerCase());
                    }
                }
            }
        }
        // seulement les liens internes ; donneur_id n'a pas de clé étrangère
        assertEquals(Set.of("recompense.partenaire_id->partenaire", "echange_recompense.recompense_id->recompense"), fks);
    }
}
