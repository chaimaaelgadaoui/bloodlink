package com.bloodlink.request.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "donneur_notifie",
       uniqueConstraints = @UniqueConstraint(columnNames = {"demande_id", "donneur_id"}))
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class DonneurNotifie {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "demande_id", nullable = false)
    private DemandeDon demande;

    @Column(name = "donneur_id", nullable = false)
    private Long donneurId;

    private Double distanceKm;

    @Column(nullable = false)
    private LocalDateTime dateNotification;

    @PrePersist
    void onCreate() {
        if (dateNotification == null) dateNotification = LocalDateTime.now();
    }
}