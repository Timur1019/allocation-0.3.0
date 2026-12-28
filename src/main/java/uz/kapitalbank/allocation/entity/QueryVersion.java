package uz.kapitalbank.allocation.entity;

import io.jmix.core.entity.annotation.JmixGeneratedValue;
import io.jmix.core.metamodel.annotation.DependsOnProperties;
import io.jmix.core.metamodel.annotation.InstanceName;
import io.jmix.core.metamodel.annotation.JmixEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * State of the queries and formula of a metric, an object group or a link load during a period of dates.
 */
@JmixEntity
@Table(schema = "alloc", name = "QUERY_VERSION", indexes = {
        @Index(name = "IDX_QUERY_VERSION_OWNER", columnList = "OWNER_TYPE, OWNER_ID, VERSION_NO", unique = true)
})
@Entity
public class QueryVersion {
    @JmixGeneratedValue
    @Column(name = "ID", nullable = false)
    @Id
    private UUID id;

    @Version
    @Column(name = "VERSION", nullable = false)
    private Integer version;

    @Column(name = "OWNER_TYPE", nullable = false, length = 16)
    private String ownerType;

    @Column(name = "OWNER_ID", nullable = false)
    private UUID ownerId;

    @Column(name = "VERSION_NO", nullable = false)
    private Integer versionNo;

    @Lob
    @Column(name = "QUERY_TEXT")
    private String queryText;

    @Lob
    @Column(name = "FORMULA")
    private String formula;

    @Lob
    @Column(name = "DETAIL_SQL")
    private String detailSql;

    @Lob
    @Column(name = "LONG_DESCRIPTION")
    private String longDescription;

    @Column(name = "VALID_FROM", nullable = false)
    private LocalDate validFrom;

    @Column(name = "VALID_TO")
    private LocalDate validTo;

    @CreatedBy
    @Column(name = "CREATED_BY", length = 100)
    private String createdBy;

    @CreatedDate
    @Column(name = "CREATED_DATE")
    private OffsetDateTime createdDate;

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

    public QueryOwnerType getOwnerType() {
        return ownerType == null ? null : QueryOwnerType.fromId(ownerType);
    }

    public void setOwnerType(QueryOwnerType ownerType) {
        this.ownerType = ownerType == null ? null : ownerType.getId();
    }

    public UUID getOwnerId() {
        return ownerId;
    }

    public void setOwnerId(UUID ownerId) {
        this.ownerId = ownerId;
    }

    public Integer getVersionNo() {
        return versionNo;
    }

    public void setVersionNo(Integer versionNo) {
        this.versionNo = versionNo;
    }

    public String getQueryText() {
        return queryText;
    }

    public void setQueryText(String queryText) {
        this.queryText = queryText;
    }

    public String getFormula() {
        return formula;
    }

    public void setFormula(String formula) {
        this.formula = formula;
    }

    public String getDetailSql() {
        return detailSql;
    }

    public void setDetailSql(String detailSql) {
        this.detailSql = detailSql;
    }

    public LocalDate getValidFrom() {
        return validFrom;
    }

    public void setValidFrom(LocalDate validFrom) {
        this.validFrom = validFrom;
    }

    public LocalDate getValidTo() {
        return validTo;
    }

    public void setValidTo(LocalDate validTo) {
        this.validTo = validTo;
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

    @InstanceName
    @DependsOnProperties({"versionNo", "validFrom"})
    public String getInstanceName() {
        return "%s · %s".formatted(versionNo, validFrom);
    }

    public String getLongDescription() {
        return longDescription;
    }

    public void setLongDescription(String longDescription) {
        this.longDescription = longDescription;
    }
}
