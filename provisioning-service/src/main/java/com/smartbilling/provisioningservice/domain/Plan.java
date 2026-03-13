package com.smartbilling.provisioningservice.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(schema = "provisioning", name = "plans")
public class Plan {

    @Id
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;

    @Column(name = "name")
    private String name;

    @Column(name = "tier")
    private Integer tier;

    @Column(name = "monthly_fee", precision = 10, scale = 2)
    private BigDecimal monthlyFee;

    @Column(name = "data_allowance_gb", precision = 10, scale = 3)
    private BigDecimal dataAllowanceGb;

    @Column(name = "voice_minutes")
    private Integer voiceMinutes;

    @Column(name = "sms_count")
    private Integer smsCount;

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(name = "required_network_flags", columnDefinition = "TEXT[]")
    private String[] requiredNetworkFlags;

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(name = "available_regions", columnDefinition = "TEXT[]")
    private String[] availableRegions;

    @Column(name = "active")
    private Boolean active;

    @Column(name = "created_at")
    private OffsetDateTime createdAt;

    protected Plan() {}

    public UUID getId() { return id; }
    public String getName() { return name; }
    public Integer getTier() { return tier; }
    public BigDecimal getMonthlyFee() { return monthlyFee; }
    public BigDecimal getDataAllowanceGb() { return dataAllowanceGb; }
    public Integer getVoiceMinutes() { return voiceMinutes; }
    public Integer getSmsCount() { return smsCount; }
    public String[] getRequiredNetworkFlags() { return requiredNetworkFlags; }
    public String[] getAvailableRegions() { return availableRegions; }
    public Boolean getActive() { return active; }
}
