package com.bloodlink.request.front;

import com.bloodlink.request.client.CentreClient;
import com.bloodlink.request.dto.CreerDemandeRequest;
import com.bloodlink.request.dto.DemandeResponse;
import com.bloodlink.request.dto.RepondreRequest;
import com.bloodlink.request.dto.ValiderDonRequest;
import com.bloodlink.request.entity.DemandeDon;
import com.bloodlink.request.entity.Don;
import com.bloodlink.request.enums.GroupeSanguin;
import com.bloodlink.request.enums.NiveauUrgence;
import com.bloodlink.request.enums.TypeReponse;
import com.bloodlink.request.front.FrontMapper.*;
import com.bloodlink.request.repository.DemandeDonRepository;
import com.bloodlink.request.repository.DonRepository;
import com.bloodlink.request.repository.ReponseDonneurRepository;
import com.bloodlink.request.security.IdentiteResolver;
import com.bloodlink.request.security.IdentiteResolver.Utilisateur;
import com.bloodlink.request.service.DemandeService;
import com.bloodlink.request.service.DonService;
import com.bloodlink.request.service.ReponseService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * API utilisée par le frontend (via la gateway) : mêmes URL et mêmes formats que frontend/src/api/requestApi.ts.
 * L'utilisateur (centre ou donneur) est identifié par son JWT.
 */
@Tag(name = "API frontend", description = "Endpoints appeles par le frontend via la gateway (JWT obligatoire)")
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class FrontApiController {

    private static final Set<String> STATUTS_OUVERTS = Set.of("EN_ATTENTE", "EN_COURS");

    private final IdentiteResolver identite;
    private final DemandeService demandeService;
    private final ReponseService reponseService;
    private final DonService donService;
    private final DemandeDonRepository demandeRepository;
    private final ReponseDonneurRepository reponseRepository;
    private final DonRepository donRepository;
    private final CentreClient centreClient;

    /** Centre : ses demandes. Donneur : les demandes ouvertes (alertes) + celles auxquelles il a répondu. */
    @Operation(summary = "Lister les demandes", description = "Centre : ses demandes. Donneur : les demandes ouvertes et celles auxquelles il a repondu.")
    @ApiResponse(responseCode = "200", description = "Liste des demandes")
    @ApiResponse(responseCode = "401", description = "Token absent ou invalide")
    @GetMapping("/requests")
    @Transactional(readOnly = true)
    public List<DemandeFront> lister(@RequestHeader(value = "Authorization", required = false) String auth) {
        Utilisateur u = identite.depuis(auth);

        if ("CENTRE".equals(u.role())) {
            return demandeRepository.findByCentreIdOrderByDateCreationDesc(u.id()).stream()
                    .map(d -> FrontMapper.demande(d, null))
                    .toList();
        }
        if ("DONNEUR".equals(u.role())) {
            Map<Long, String> mesReponses = new HashMap<>();
            for (var r : reponseRepository.findByDonneurId(u.id())) {
                if (r.getDemande() != null && r.getReponse() != null) {
                    mesReponses.putIfAbsent(r.getDemande().getId(), r.getReponse().name());
                }
            }
            LocalDateTime maintenant = LocalDateTime.now();
            // Une seule requete par centre, meme s'il a plusieurs demandes ouvertes
            Map<Long, Optional<CentreClient.Fiche>> fiches = new HashMap<>();
            List<DemandeFront> resultat = new ArrayList<>();
            demandeRepository.findAll().stream()
                    .filter(d -> mesReponses.containsKey(d.getId())
                            || (d.getStatut() != null && STATUTS_OUVERTS.contains(d.getStatut().name())
                                && (d.getDateExpiration() == null || d.getDateExpiration().isAfter(maintenant))))
                    .sorted(Comparator.comparing(DemandeDon::getDateCreation,
                            Comparator.nullsLast(Comparator.reverseOrder())))
                    .forEach(d -> {
                        try {
                            CentreClient.Fiche fiche = fiches
                                    .computeIfAbsent(d.getCentreId(), centreClient::ficheDuCentre)
                                    .orElse(null);
                            resultat.add(FrontMapper.demande(d, mesReponses.get(d.getId()), fiche));
                        } catch (RuntimeException e) {
                            System.err.println("Demande " + d.getId() + " ignoree : " + e);
                        }
                    });
            return resultat;
        }
        throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Rôle non autorisé");
    }

    /** Le centre crée une demande urgente (le centre = l'utilisateur connecté). */
    @Operation(summary = "Creer une demande urgente (centre)", description = "La demande est enregistree puis publiee sur le topic demande-creee.")
    @ApiResponse(responseCode = "201", description = "Demande creee")
    @ApiResponse(responseCode = "400", description = "Donnees invalides ou date passee")
    @ApiResponse(responseCode = "403", description = "Role CENTRE requis")
    @PostMapping("/requests")
    public ResponseEntity<DemandeFront> creer(@RequestHeader(value = "Authorization", required = false) String auth,
                                              @RequestBody CreerDemandeFront body) {
        Utilisateur u = identite.exiger(auth, "CENTRE");
        GroupeSanguin groupe = FrontMapper.groupe(body.groupeSanguinDemande());
        NiveauUrgence urgence = FrontMapper.urgence(body.urgence());
        LocalDateTime expiration = FrontMapper.date(body.dateExpiration());

        if (groupe == null || urgence == null || body.quantiteNecessaire() == null || body.quantiteNecessaire() < 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Demande invalide");
        }
        if (expiration != null && !expiration.isAfter(LocalDateTime.now())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La date d'expiration doit être dans le futur");
        }

        // Position de la demande = position du centre ; sans position si indisponible [SCRUM-245]
        CentreClient.Position position = centreClient.positionDuCentre(u.id())
                .orElse(new CentreClient.Position(null, null));
        DemandeResponse creee = demandeService.creer(new CreerDemandeRequest(
                u.id(), groupe, body.quantiteNecessaire(), urgence, position.latitude(), position.longitude(), expiration));
        DemandeDon demande = demandeRepository.findById(creee.id()).orElseThrow();
        return ResponseEntity.status(HttpStatus.CREATED).body(FrontMapper.demande(demande, null));
    }

    /** Le donneur confirme ou décline (le donneur = l'utilisateur connecté). */
    @Operation(summary = "Repondre a une demande (donneur)", description = "CONFIRME planifie un don ; DECLINE enregistre seulement la reponse.")
    @ApiResponse(responseCode = "409", description = "Demande fermee, expiree ou deja repondu")
    @PostMapping("/requests/{id}/respond")
    public DemandeFront repondre(@PathVariable Long id,
                                 @RequestHeader(value = "Authorization", required = false) String auth,
                                 @RequestBody RepondreFront body) {
        Utilisateur u = identite.exiger(auth, "DONNEUR");
        TypeReponse type;
        try {
            type = TypeReponse.valueOf(body.reponse());
        } catch (RuntimeException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Réponse invalide (CONFIRME ou DECLINE)");
        }
        reponseService.repondre(id, new RepondreRequest(u.id(), type));
        DemandeDon demande = demandeRepository.findById(id).orElseThrow();
        return FrontMapper.demande(demande, type.name());
    }

    /** Le centre voit les réponses des donneurs à sa demande. */
    @Operation(summary = "Reponses des donneurs a une demande (centre)")
    @ApiResponse(responseCode = "403", description = "La demande appartient a un autre centre")
    @ApiResponse(responseCode = "404", description = "Demande introuvable")
    @GetMapping("/requests/{id}/responses")
    @Transactional(readOnly = true)
    public List<ReponseFront> reponses(@PathVariable Long id,
                                       @RequestHeader(value = "Authorization", required = false) String auth) {
        Utilisateur u = identite.exiger(auth, "CENTRE");
        DemandeDon demande = demandeRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Demande " + id + " introuvable"));
        verifierCentre(demande, u);

        Map<Long, Don> dons = donRepository.findByDemandeId(id).stream()
                .collect(Collectors.toMap(Don::getDonneurId, d -> d, (a, b) -> a));

        return reponseRepository.findByDemandeIdOrderByDateReponseDesc(id).stream()
                .map(r -> new ReponseFront(
                        FrontMapper.donneur(r.getDonneurId()),
                        r.getReponse().name(),
                        dons.containsKey(r.getDonneurId())
                                ? FrontMapper.don(dons.get(r.getDonneurId()))
                                : FrontMapper.aucunDon(r.getDonneurId(), demande, r.getDateReponse())))
                .toList();
    }

    /** Le centre valide un don. */
    @Operation(summary = "Valider un don (centre)", description = "Le don passe a VALIDE et l evenement don-valide est publie.")
    @ApiResponse(responseCode = "409", description = "Don deja valide ou annule")
    @PostMapping("/donations/{id}/validate")
    @Transactional
    public DonFront valider(@PathVariable Long id,
                            @RequestHeader(value = "Authorization", required = false) String auth) {
        Utilisateur u = identite.exiger(auth, "CENTRE");
        Don don = donRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Don " + id + " introuvable"));
        verifierCentre(don.getDemande(), u);

        String validePar = u.email() != null ? u.email() : "centre-" + u.id();
        donService.valider(id, new ValiderDonRequest(validePar));
        return FrontMapper.don(donRepository.findById(id).orElseThrow());
    }

    private void verifierCentre(DemandeDon demande, Utilisateur u) {
        if (!Objects.equals(demande.getCentreId(), u.id())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Cette demande appartient à un autre centre");
        }
    }
}