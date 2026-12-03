package com.bloodlink.donor.controller;

import com.bloodlink.donor.dto.DocumentResponse;
import com.bloodlink.donor.service.DocumentService;
import com.bloodlink.donor.service.ProfilService;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;

/** Documents du donneur connecte : depot, liste, telechargement [SCRUM-74]. */
@RestController
@RequestMapping("/api/donors/me/documents")
public class DocumentController {

    private final ProfilService profilService;
    private final DocumentService documentService;

    public DocumentController(ProfilService profilService, DocumentService documentService) {
        this.profilService = profilService;
        this.documentService = documentService;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<DocumentResponse> deposer(
            @RequestHeader(value = "X-User-Id", required = false) String userId,
            @RequestHeader(value = "X-User-Role", required = false) String role,
            @RequestPart("fichier") MultipartFile fichier) {
        Long donneurId = donneurConnecte(userId, role);
        return ResponseEntity.status(HttpStatus.CREATED).body(documentService.deposer(donneurId, fichier));
    }

    @GetMapping
    public List<DocumentResponse> lister(
            @RequestHeader(value = "X-User-Id", required = false) String userId,
            @RequestHeader(value = "X-User-Role", required = false) String role) {
        return documentService.lister(donneurConnecte(userId, role));
    }

    @GetMapping("/{id}")
    public ResponseEntity<Resource> telecharger(
            @RequestHeader(value = "X-User-Id", required = false) String userId,
            @RequestHeader(value = "X-User-Role", required = false) String role,
            @PathVariable("id") Long id) {
        DocumentService.Telechargement t = documentService.telecharger(donneurConnecte(userId, role), id);
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename(t.document().getNomOriginal(), StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(t.document().getTypeMime()))
                .contentLength(t.document().getTaille())
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(t.fichier());
    }

    // L'id du proprietaire vient toujours du token (via la gateway), jamais de la requete
    private Long donneurConnecte(String userId, String role) {
        Long utilisateurId = profilService.verifierDonneur(userId, role);
        return profilService.identifierProfil(utilisateurId);
    }
}