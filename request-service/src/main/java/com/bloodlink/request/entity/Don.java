package com.bloodlink.request.entity;

import com.bloodlink.request.enums.StatutDon;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "don")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class Don {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long donneurId;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "demande_id", nullable = false)
    private DemandeDon demande;

    @Column(nullable = false)
    private Integer quantite;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private StatutDon statut;

    private LocalDateTime dateDon;

    /** Agent du centre qui a validé le don. */
    private String validePar;

    private LocalDateTime dateValidation;

    @PrePersist
    void onCreate() {
        if (statut == null) statut = StatutDon.PLANIFIE;
    }
}