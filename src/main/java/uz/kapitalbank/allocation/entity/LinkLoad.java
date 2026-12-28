package uz.kapitalbank.allocation.entity;

import io.jmix.core.entity.annotation.JmixGeneratedValue;
import io.jmix.core.metamodel.annotation.InstanceName;
import io.jmix.core.metamodel.annotation.JmixEntity;
import jakarta.annotation.PostConstruct;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Lob;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedBy;
import org.springframework.data.annotation.LastModifiedDate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Query that keeps a set of object links in line with its rows: one link per returned pair of donor and receiver.
 */
@JmixEntity
@Table(schema = "alloc", name = "LINK_LOAD", indexes = {
        @Index(name = "IDX_LINK_LOAD_SYS_CODE", columnList = "SYS_CODE", unique = true),
        @Index(name = "IDX_LINK_LOAD_LINK_TYPE_ID", columnList = "LINK_TYPE_ID"),
        @Index(name = "IDX_LINK_LOAD_FROM_GROUP_ID", columnList = "FROM_GROUP_ID"),
        @Index(name = "IDX_LINK_LOAD_TO_GROUP_ID", columnList = "TO_GROUP_ID"),
        @Index(name = "IDX_LINK_LOAD_WEIGHT_METRIC_ID", columnList = "WEIGHT_METRIC_ID")
})
@Entity
public class LinkLoad implements HasSysCode {
    @JmixGeneratedValue
    @Column(name = "ID", nullable = false)
    @Id
    private UUID id;

    @Version
    @Column(name = "VERSION", nullable = false)
    private Integer version;

    @Column(name = "SYS_CODE", nullable = false, length = 20)
    private String sysCode;

    @InstanceName
    @Column(name = "NAME", nullable = false, length = 256)
    private String name;

    @JoinColumn(name = "LINK_TYPE_ID", nullable = false)
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private LinkType linkType;

    @JoinColumn(name = "FROM_GROUP_ID", nullable = false)
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private ObjectGroup fromGroup;

    @JoinColumn(name = "TO_GROUP_ID", nullable = false)
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private ObjectGroup toGroup;

    @Column(name = "WEIGHT_MODE", nullable = false, length = 12)
    private String weightMode = "EQUAL";

    @Column(name = "WEIGHT_PCT", precision = 9, scale = 4)
    private BigDecimal weightPct;

    @Column(name = "WEIGHT_AMOUNT", precision = 28, scale = 2)
    private BigDecimal weightAmount;

    @JoinColumn(name = "WEIGHT_METRIC_ID")
    @ManyToOne(fetch = FetchType.LAZY)
    private Metric weightMetric;

    @Lob
    @Column(name = "LOAD_SQL", nullable = false)
    private String loadSql;

    @Lob
    @Column(name = "DETAIL_SQL")
    private String detailSql;

    @Column(name = "SCHEDULE_CRON", length = 64)
    private String scheduleCron;

    @Column(name = "START_DATE", nullable = false)
    private LocalDate startDate;

    @Column(name = "DESCRIPTION", length = 512)
    private String description;

    @Column(name = "LAST_SYNC_AT")
    private LocalDateTime lastSyncAt;

    @Column(name = "LAST_SYNC_STATUS", length = 16)
    private String lastSyncStatus;

    @CreatedBy
    @Column(name = "CREATED_BY", length = 100)
    private String createdBy;

    @CreatedDate
    @Column(name = "CREATED_DATE")
    private OffsetDateTime createdDate;

    @LastModifiedBy
    @Column(name = "LAST_MODIFIED_BY", length = 100)
    private String lastModifiedBy;

    @LastModifiedDate
    @Column(name = "LAST_MODIFIED_DATE")
    private OffsetDateTime lastModifiedDate;

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public Integer getVersion() {
        return version;
    }

    public void setVersion(Integer version) {
        this.version = version;
    }

    @Override
    public String getSysCode() {
        return sysCode;
    }

    @Override
    public void setSysCode(String sysCode) {
        this.sysCode = sysCode;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public LinkType getLinkType() {
        return linkType;
    }

    public void setLinkType(LinkType linkType) {
        this.linkType = linkType;
    }

    public ObjectGroup getFromGroup() {
        return fromGroup;
    }

    public void setFromGroup(ObjectGroup fromGroup) {
        this.fromGroup = fromGroup;
    }

    public ObjectGroup getToGroup() {
        return toGroup;
    }

    public void setToGroup(ObjectGroup toGroup) {
        this.toGroup = toGroup;
    }

    public BigDecimal getWeightPct() {
        return weightPct;
    }

    public void setWeightPct(BigDecimal weightPct) {
        this.weightPct = weightPct;
    }

    public BigDecimal getWeightAmount() {
        return weightAmount;
    }

    public void setWeightAmount(BigDecimal weightAmount) {
        this.weightAmount = weightAmount;
    }

    public Metric getWeightMetric() {
        return weightMetric;
    }

    public void setWeightMetric(Metric weightMetric) {
        this.weightMetric = weightMetric;
    }

    public String getLoadSql() {
        return loadSql;
    }

    public void setLoadSql(String loadSql) {
        this.loadSql = loadSql;
    }

    public String getScheduleCron() {
        return scheduleCron;
    }

    public void setScheduleCron(String scheduleCron) {
        this.scheduleCron = scheduleCron;
    }

    public LocalDate getStartDate() {
        return startDate;
    }

    public void setStartDate(LocalDate startDate) {
        this.startDate = startDate;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public LocalDateTime getLastSyncAt() {
        return lastSyncAt;
    }

    public void setLastSyncAt(LocalDateTime lastSyncAt) {
        this.lastSyncAt = lastSyncAt;
    }

    public String getLastSyncStatus() {
        return lastSyncStatus;
    }

    public void setLastSyncStatus(String lastSyncStatus) {
        this.lastSyncStatus = lastSyncStatus;
    }

    public String getCreatedBy() {
        return createdBy;
    }

    public void setCreatedBy(String createdBy) {
        this.createdBy = createdBy;
    }

    public OffsetDateTime getCreatedDate() {
        return createdDate;
    }

    public void setCreatedDate(OffsetDateTime createdDate) {
        this.createdDate = createdDate;
    }

    public String getLastModifiedBy() {
        return lastModifiedBy;
    }

    public void setLastModifiedBy(String lastModifiedBy) {
        this.lastModifiedBy = lastModifiedBy;
    }

    public OffsetDateTime getLastModifiedDate() {
        return lastModifiedDate;
    }

    public void setLastModifiedDate(OffsetDateTime lastModifiedDate) {
        this.lastModifiedDate = lastModifiedDate;
    }

    public WeightMode getWeightMode() {
        return weightMode == null ? null : WeightMode.fromId(weightMode);
    }

    public void setWeightMode(WeightMode weightMode) {
        this.weightMode = weightMode == null ? null : weightMode.getId();
    }

    @Override
    public String sysCodePrefix() {
        return "LLD";
    }

    @PostConstruct
    public void initStartDate() {
        if (startDate == null) {
            startDate = LocalDate.now();
        }
    }

    public String getDetailSql() {
        return detailSql;
    }

    public void setDetailSql(String detailSql) {
        this.detailSql = detailSql;
    }
}
