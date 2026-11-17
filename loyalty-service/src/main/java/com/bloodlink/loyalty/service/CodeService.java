package com.bloodlink.loyalty.service;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Locale;

import com.bloodlink.loyalty.dto.CodeResponse;
import com.bloodlink.loyalty.entity.EchangeRecompense;
import com.bloodlink.loyalty.exception.ApiException;
import com.bloodlink.loyalty.repository.EchangeRecompenseRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;

/**
 * Verification et utilisation d'un code [SCRUM-82] (ADMIN, au nom du partenaire).
 * L'utilisation est une mise a jour conditionnelle atomique (statut GENERE -> UTILISE) : un code ne peut etre
 * utilise qu'une seule fois, meme avec des requetes simultanees.
 */
@Service
public class CodeService {

    private static final Logger log = LoggerFactory.getLogger(CodeService.class);

    private final EchangeRecompenseRepository echangeRepository;
    private final TransactionOperations transaction;

    public CodeService(EchangeRecompenseRepository echangeRepository, TransactionOperations transaction) {
        this.echangeRepository = echangeRepository;
        this.transaction = transaction;
    }

    public CodeResponse consulter(String codeBrut) {
        String code = normaliser(codeBrut);
        return transaction.execute(status -> echangeRepository.trouverParCode(code).map(CodeResponse::from)
                .orElseThrow(() -> codeInconnu()));
    }

    public CodeResponse utiliser(String codeBrut) {
        String code = normaliser(codeBrut);
        return transaction.execute(status -> {
            int modifies = echangeRepository.marquerUtilise(code, LocalDateTime.now().truncatedTo(ChronoUnit.MICROS));
            EchangeRecompense echange = echangeRepository.trouverParCode(code).orElse(null);
            if (echange == null) {
                throw codeInconnu();
            }
            if (modifies == 0) {
                throw ApiException.conflit("CODE_DEJA_UTILISE", "Ce code a deja ete utilise");
            }
            log.info("Code utilise : echangeId={}, recompenseId={}", echange.getId(), echange.getRecompense().getId());
            return CodeResponse.from(echange);
        });
    }

    /** Majuscules et sans espaces : "bl-abcd-..." == "BL-ABCD-...". */
    static String normaliser(String code) {
        return code == null ? "" : code.trim().toUpperCase(Locale.ROOT);
    }

    private static ApiException codeInconnu() {
        return ApiException.introuvable("CODE_INCONNU", "Code inconnu");
    }
}
