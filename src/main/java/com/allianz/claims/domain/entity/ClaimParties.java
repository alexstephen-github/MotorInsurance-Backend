package com.allianz.claims.domain.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Entity
@Table(name = "claim_parties")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ClaimParties {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "claim_id", nullable = false, unique = true)
    private Claim claim;

    @Column(name = "injuries_reported", nullable = false)
    @Builder.Default
    private Boolean injuriesReported = false;

    @Column(name = "police_report_filed", nullable = false)
    @Builder.Default
    private Boolean policeReportFiled = false;

    @Column(name = "police_report_number", length = 50)
    private String policeReportNumber;

    @Column(name = "other_driver_name", length = 100)
    private String otherDriverName;

    @Column(name = "other_vehicle_reg", length = 20)
    private String otherVehicleReg;

    @Column(name = "other_insurer", length = 100)
    private String otherInsurer;
}
