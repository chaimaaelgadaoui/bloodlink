package com.bloodlink.donor.service;

import com.bloodlink.donor.dto.DocumentResponse;
import com.bloodlink.donor.entity.DocumentDonneur;
import com.bloodlink.donor.exception.DocumentIntrouvableException;
import com.bloodlink.donor.exception.FichierInvalideException;
import com.bloodlink.donor.repository.DocumentDonneurRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.UUID;

/** Depot, liste et telechargement des documents d'un donneur [SCRUM-74]. */
@Service
public class DocumentService {

    private static final Logger log = LoggerFactory.getLogger(DocumentService.class);
    private static final long TAILLE_MAX = 5L * 1024 * 1024;

    private static final byte[] SIGNATURE_PDF = {0x25, 0x50, 0x44, 0x46, 0x2D};
    private static final byte[] SIGNATURE_PNG = {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
    private static final byte[] SIGNATURE_JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};

    private final DocumentDonneurRepository repository;
    private final Path racine;

    public DocumentService(DocumentDonneurRepository repository,
                           @Value("${bloodlink.documents.dossier:uploads/documents}") String dossier) {
        this.repository = repository;
        this.racine = Paths.get(dossier).toAbsolutePath().normalize();
        try {
            Files.createDirectories(racine);
        } catch (IOException e) {
            throw new UncheckedIOException("Impossible de creer le dossier des documents : " + racine, e);
        }
    }

    public record Telechargement(DocumentDonneur document, Resource fichier) {}

    private record TypeDetecte(String mime, String extension) {}

    public DocumentResponse deposer(Long donneurId, MultipartFile fichier) {
        if (fichier == null || fichier.isEmpty()) {
            throw new FichierInvalideException("Le fichier est vide");
        }
        if (fichier.getSize() > TAILLE_MAX) {
            throw new FichierInvalideException("Fichier trop volumineux : 5 Mo maximum");
        }

        TypeDetecte type = detecterType(fichier);
        String nomStockage = UUID.randomUUID() + type.extension();
        Path cible = racine.resolve(nomStockage).normalize();
        if (!cible.startsWith(racine)) {
            throw new FichierInvalideException("Nom de fichier invalide");
        }

        try (InputStream in = fichier.getInputStream()) {
            Files.copy(in, cible);
        } catch (IOException e) {
            throw new UncheckedIOException("Echec de l'enregistrement du fichier", e);
        }

        DocumentDonneur doc = new DocumentDonneur();
        doc.setDonneurId(donneurId);
        doc.setNomOriginal(nettoyerNom(fichier.getOriginalFilename(), type.extension()));
        doc.setTypeMime(type.mime());
        doc.setTaille(fichier.getSize());
        doc.setNomStockage(nomStockage);
        try {
            DocumentDonneur sauve = repository.save(doc);
            log.info("Document {} depose par le donneur {}", sauve.getId(), donneurId);
            return DocumentResponse.from(sauve);
        } catch (RuntimeException e) {
            supprimerSansErreur(cible);
            throw e;
        }
    }

    @com.bloodlink.donor.audit.AuditAcces(action = "DOCUMENTS_LISTES",
            cible = com.bloodlink.donor.audit.AuditAcces.Cible.DONNEUR_EN_ARGUMENT)
    public List<DocumentResponse> lister(Long donneurId) {
        return repository.findByDonneurIdOrderByDateDepotDesc(donneurId).stream()
                .map(DocumentResponse::from)
                .toList();
    }

    @com.bloodlink.donor.audit.AuditAcces(action = "DOCUMENT_TELECHARGE",
            cible = com.bloodlink.donor.audit.AuditAcces.Cible.DONNEUR_EN_ARGUMENT)
    public Telechargement telecharger(Long donneurId, Long documentId) {
        DocumentDonneur doc = repository.findByIdAndDonneurId(documentId, donneurId)
                .orElseThrow(DocumentIntrouvableException::new);
        Path chemin = racine.resolve(doc.getNomStockage()).normalize();
        if (!chemin.startsWith(racine) || !Files.isRegularFile(chemin)) {
            log.warn("Fichier manquant sur le disque pour le document {}", doc.getId());
            throw new DocumentIntrouvableException();
        }
        return new Telechargement(doc, new FileSystemResource(chemin));
    }

    // On lit les premiers octets : l'extension et le type annonce peuvent etre falsifies
    private TypeDetecte detecterType(MultipartFile fichier) {
        byte[] entete;
        try (InputStream in = fichier.getInputStream()) {
            entete = in.readNBytes(8);
        } catch (IOException e) {
            throw new FichierInvalideException("Fichier illisible");
        }
        if (commencePar(entete, SIGNATURE_PDF)) return new TypeDetecte("application/pdf", ".pdf");
        if (commencePar(entete, SIGNATURE_PNG)) return new TypeDetecte("image/png", ".png");
        if (commencePar(entete, SIGNATURE_JPEG)) return new TypeDetecte("image/jpeg", ".jpg");
        throw new FichierInvalideException("Type non autorise : seuls les fichiers PDF, PNG et JPEG sont acceptes");
    }

    private static boolean commencePar(byte[] donnees, byte[] signature) {
        if (donnees.length < signature.length) return false;
        for (int i = 0; i < signature.length; i++) {
            if (donnees[i] != signature[i]) return false;
        }
        return true;
    }

    // Le nom d'origine sert seulement a l'affichage : on retire chemin, caracteres de controle et guillemets
    private static String nettoyerNom(String nom, String extension) {
        if (nom == null) return "document" + extension;
        String seul = nom.replace('\\', '/');
        seul = seul.substring(seul.lastIndexOf('/') + 1);
        seul = seul.replaceAll("[\\p{Cntrl}\"]", "").trim();
        if (seul.isEmpty()) return "document" + extension;
        return seul.length() > 255 ? seul.substring(0, 255) : seul;
    }

    private void supprimerSansErreur(Path chemin) {
        try {
            Files.deleteIfExists(chemin);
        } catch (IOException e) {
            log.warn("Impossible de supprimer le fichier orphelin {}", chemin.getFileName());
        }
    }
}