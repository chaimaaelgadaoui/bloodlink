package com.bloodlink.request.entity;

import com.bloodlink.request.enums.TypeReponse;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "reponse_donneur",
       uniqueConstraints = @UniqueConstraint(columnNames = {"demande_id", "donneur_id"}))
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class ReponseDonneur {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "demande_id", nullable = false)
    private DemandeDon demande;

    @Column(name = "donneur_id", nullable = false)
    private Long donneurId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TypeReponse reponse;

    @Column(nullable = false)
    private LocalDateTime dateReponse;

    @PrePersist
    void onCreate() {
        if (dateReponse == null) dateReponse = LocalDateTime.now();
    }
}