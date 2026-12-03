package com.bloodlink.donor.service;

import com.bloodlink.donor.chiffrement.ChiffrementDonnees;
import com.bloodlink.donor.dto.DocumentResponse;
import com.bloodlink.donor.entity.DocumentDonneur;
import com.bloodlink.donor.exception.DocumentIntrouvableException;
import com.bloodlink.donor.exception.FichierInvalideException;
import com.bloodlink.donor.repository.DocumentDonneurRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockMultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Tests des documents du donneur [SCRUM-74] : type reel, taille, nom de fichier, proprietaire. Sans base ni Spring [SCRUM-89].
 * [SCRUM-102] + le contenu est chiffre sur le disque et dechiffre au telechargement.
 */
class DocumentServiceTest {

    private static final byte[] PDF = "%PDF-1.7 contenu de test".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] PNG = {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00, 0x00};
    private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0x00, 0x00};

    @TempDir
    Path dossier;

    private final DocumentDonneurRepository repository = mock(DocumentDonneurRepository.class);
    private DocumentService service;

    /** Cle generee pour le test : aucune cle ecrite dans le code [SCRUM-102]. */
    private static ChiffrementDonnees chiffrementDeTest() {
        byte[] cle = new byte[32];
        new SecureRandom().nextBytes(cle);
        return new ChiffrementDonnees(Base64.getEncoder().encodeToString(cle));
    }

    @BeforeEach
    void preparer() {
        service = new DocumentService(repository, chiffrementDeTest(), dossier.toString());
        when(repository.save(any(DocumentDonneur.class))).thenAnswer(appel -> appel.getArgument(0));
    }

    private static MockMultipartFile fichier(String nom, byte[] contenu) {
        return new MockMultipartFile("fichier", nom, "application/octet-stream", contenu);
    }

    private long nombreDeFichiers() throws IOException {
        try (Stream<Path> fichiers = Files.list(dossier)) {
            return fichiers.count();
        }
    }

    private DocumentDonneur documentEnregistre() {
        ArgumentCaptor<DocumentDonneur> capture = ArgumentCaptor.forClass(DocumentDonneur.class);
        verify(repository).save(capture.capture());
        return capture.getValue();
    }

    // ---------- Depot ----------

    @Test
    @DisplayName("1. Vrai PDF : accepte, enregistre sous un nom aleatoire (UUID) dans le bon dossier")
    void pdfAccepte() {
        DocumentResponse reponse = service.deposer(1L, fichier("analyse.pdf", PDF));

        assertEquals("application/pdf", reponse.typeMime());
        assertEquals("analyse.pdf", reponse.nomOriginal());
        assertEquals((long) PDF.length, reponse.taille());
        DocumentDonneur document = documentEnregistre();
        assertEquals(1L, document.getDonneurId());
        assertTrue(document.getNomStockage().matches("[0-9a-f-]{36}\\.pdf"));
        assertTrue(Files.exists(dossier.resolve(document.getNomStockage())));
    }

    @Test
    @DisplayName("2. Vraie image PNG : acceptee")
    void pngAccepte() {
        assertEquals("image/png", service.deposer(1L, fichier("carte.png", PNG)).typeMime());
    }

    @Test
    @DisplayName("3. Vraie image JPEG : acceptee")
    void jpegAccepte() {
        assertEquals("image/jpeg", service.deposer(1L, fichier("photo.jpg", JPEG)).typeMime());
        assertTrue(documentEnregistre().getNomStockage().endsWith(".jpg"));
    }

    @Test
    @DisplayName("4. Faux PDF (texte renomme en .pdf) : refuse, rien n'est ecrit sur le disque")
    void fauxPdfRefuse() throws IOException {
        byte[] faux = "je ne suis pas un vrai PDF".getBytes(StandardCharsets.UTF_8);

        assertThrows(FichierInvalideException.class, () -> service.deposer(1L, fichier("analyse.pdf", faux)));
        verify(repository, never()).save(any(DocumentDonneur.class));
        assertEquals(0, nombreDeFichiers());
    }

    @Test
    @DisplayName("5. Fichier vide : refuse")
    void fichierVideRefuse() {
        assertThrows(FichierInvalideException.class, () -> service.deposer(1L, fichier("vide.pdf", new byte[0])));
    }

    @Test
    @DisplayName("6. Plus de 5 Mo : refuse, rien n'est ecrit sur le disque")
    void fichierTropGrosRefuse() throws IOException {
        byte[] gros = new byte[5 * 1024 * 1024 + 1];
        System.arraycopy(PDF, 0, gros, 0, PDF.length);

        assertThrows(FichierInvalideException.class, () -> service.deposer(1L, fichier("gros.pdf", gros)));
        assertEquals(0, nombreDeFichiers());
    }

    @Test
    @DisplayName("7. Nom de fichier dangereux (..\\..\\etc\\secret.pdf) : rien n'est ecrit hors du dossier")
    void nomDangereux() {
        DocumentResponse reponse = service.deposer(1L, fichier("..\\..\\etc\\secret.pdf", PDF));

        assertEquals("secret.pdf", reponse.nomOriginal());
        DocumentDonneur document = documentEnregistre();
        assertFalse(document.getNomStockage().contains(".."));
        assertTrue(Files.exists(dossier.resolve(document.getNomStockage())));
    }

    // ---------- Liste et telechargement ----------

    @Test
    @DisplayName("8. Critere du ticket : le document d'un AUTRE donneur est introuvable (404)")
    void documentDunAutreDonneur() {
        when(repository.findByIdAndDonneurId(7L, 2L)).thenReturn(Optional.empty());

        assertThrows(DocumentIntrouvableException.class, () -> service.telecharger(2L, 7L));
    }

    @Test
    @DisplayName("9. Le donneur telecharge SON document")
    void telechargerSonDocument() {
        service.deposer(1L, fichier("analyse.pdf", PDF));
        DocumentDonneur document = documentEnregistre();
        when(repository.findByIdAndDonneurId(7L, 1L)).thenReturn(Optional.of(document));

        DocumentService.Telechargement telechargement = service.telecharger(1L, 7L);

        assertTrue(telechargement.fichier().exists());
        assertEquals("analyse.pdf", telechargement.document().getNomOriginal());
    }

    @Test
    @DisplayName("10. Fichier absent du disque : introuvable, sans plantage")
    void fichierManquantSurLeDisque() {
        DocumentDonneur document = new DocumentDonneur();
        document.setDonneurId(1L);
        document.setNomStockage("inexistant.pdf");
        when(repository.findByIdAndDonneurId(7L, 1L)).thenReturn(Optional.of(document));

        assertThrows(DocumentIntrouvableException.class, () -> service.telecharger(1L, 7L));
    }

    @Test
    @DisplayName("11. La liste renvoie les documents du donneur")
    void lister() {
        DocumentDonneur document = new DocumentDonneur();
        document.setDonneurId(1L);
        document.setNomOriginal("analyse.pdf");
        document.setTypeMime("application/pdf");
        document.setTaille(25L);
        when(repository.findByDonneurIdOrderByDateDepotDesc(1L)).thenReturn(List.of(document));

        List<DocumentResponse> documents = service.lister(1L);

        assertEquals(1, documents.size());
        assertEquals("analyse.pdf", documents.get(0).nomOriginal());
    }

    // ---------- Chiffrement sur le disque [SCRUM-102] ----------

    @Test
    @DisplayName("12. SCRUM-102 : le fichier sur le disque est chiffre (illisible, ce n'est plus un PDF)")
    void fichierChiffreSurLeDisque() throws IOException {
        service.deposer(1L, fichier("analyse.pdf", PDF));

        byte[] surLeDisque = Files.readAllBytes(dossier.resolve(documentEnregistre().getNomStockage()));

        assertTrue(ChiffrementDonnees.estFichierChiffre(surLeDisque));
        assertFalse(new String(surLeDisque, StandardCharsets.ISO_8859_1).contains("%PDF"));
        assertFalse(new String(surLeDisque, StandardCharsets.ISO_8859_1).contains("contenu de test"));
    }

    @Test
    @DisplayName("13. SCRUM-102 : le telechargement redonne exactement le fichier d'origine")
    void telechargementDechiffre() throws IOException {
        service.deposer(1L, fichier("analyse.pdf", PDF));
        DocumentDonneur document = documentEnregistre();
        when(repository.findByIdAndDonneurId(7L, 1L)).thenReturn(Optional.of(document));

        byte[] telecharge = service.telecharger(1L, 7L).fichier().getContentAsByteArray();

        assertArrayEquals(PDF, telecharge);
    }

    @Test
    @DisplayName("14. SCRUM-102 : un ancien fichier encore en clair reste telechargeable")
    void ancienFichierEnClair() throws IOException {
        Files.write(dossier.resolve("ancien.pdf"), PDF);
        DocumentDonneur document = new DocumentDonneur();
        document.setDonneurId(1L);
        document.setNomStockage("ancien.pdf");
        when(repository.findByIdAndDonneurId(7L, 1L)).thenReturn(Optional.of(document));

        assertArrayEquals(PDF, service.telecharger(1L, 7L).fichier().getContentAsByteArray());
    }
}
