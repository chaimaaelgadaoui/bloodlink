package com.bloodlink.request.service;

import com.bloodlink.request.dto.CreerDemandeRequest;
import com.bloodlink.request.dto.DemandeResponse;
import com.bloodlink.request.entity.DemandeDon;
import com.bloodlink.request.kafka.DemandeCreeeProducer;
import com.bloodlink.request.repository.DemandeDonRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class DemandeService {

    private final DemandeDonRepository repository;
    private final DemandeCreeeProducer producer;

    @Transactional
    public DemandeResponse creer(CreerDemandeRequest req) {
        DemandeDon demande = DemandeDon.builder()
                .centreId(req.centreId())
                .groupeSanguin(req.groupeSanguin())
                .quantiteRequise(req.quantiteRequise())
                .niveauUrgence(req.niveauUrgence())
                .latitude(req.latitude())
                .longitude(req.longitude())
                .dateExpiration(req.dateExpiration())
                .build();

        DemandeDon saved = repository.save(demande);
        producer.publier(saved);
        return DemandeResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public List<DemandeResponse> listerParCentre(Long centreId) {
        return repository.findByCentreIdOrderByDateCreationDesc(centreId)
                .stream().map(DemandeResponse::from).toList();
    }
}