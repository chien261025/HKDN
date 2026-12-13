package com.wms.module.masterdata.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Entity
@Table(name = "wms_warehouse")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Warehouse {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 20)
    private String code;

    @Column(nullable = false)
    private String name;

    private String address;

    @Column(name = "contact_phone", length = 20)
    private String contactPhone;

    @Column(name = "trusted_ips", length = 255)
    private String trustedIps;

    @Column(name = "warehouse_type", length = 30, nullable = false)
    @Builder.Default
    private String warehouseType = "DISTRIBUTION";

    @Column(name = "region", length = 20, nullable = false)
    @Builder.Default
    private String region = "SOUTH";

    @Column(name = "is_active")
    @Builder.Default
    private Boolean isActive = true;

    @Column(name = "created_at")
    @Builder.Default
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at")
    @Builder.Default
    private Instant updatedAt = Instant.now();

    @jakarta.persistence.Transient
    private Long managerId;
}
