package com.sni.bokaticowork.core.crypto;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * Chiffre les textes de courriels enregistres avant le 05/12/2026 (lot S0-ter), par lots de 200,
 * jusqu'a ce qu'il n'en reste plus en clair. Sans effet ensuite.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LegacyEmailBodyEncryption {

    private final JdbcTemplate jdbc;
    private final SensitiveDataCipher cipher;
    private volatile boolean done;

    @Scheduled(initialDelay = 90_000, fixedDelay = 60_000)
    public void encryptBatch() {
        if (done) {
            return;
        }
        try {
            List<Map<String, Object>> rows = jdbc.queryForList(
                    "SELECT id, body_content FROM email_delivery_log WHERE body_content IS NOT NULL AND body_content NOT LIKE ? LIMIT 200",
                    SensitiveDataCipher.PREFIX + "%");
            if (rows.isEmpty()) {
                done = true;
                return;
            }
            for (Map<String, Object> row : rows) {
                jdbc.update("UPDATE email_delivery_log SET body_content = ? WHERE id = ?",
                        cipher.encrypt((String) row.get("body_content")), row.get("id"));
            }
            log.info("Securite : {} textes de courriels chiffres", rows.size());
        } catch (RuntimeException ex) {
            log.warn("Securite : chiffrement des anciens courriels en echec : {}", ex.getMessage());
        }
    }
}
