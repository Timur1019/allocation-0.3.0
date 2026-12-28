package uz.kapitalbank.allocation.entity;

import io.jmix.core.DeletePolicy;
import io.jmix.core.entity.annotation.JmixGeneratedValue;
import io.jmix.core.entity.annotation.OnDeleteInverse;
import io.jmix.core.metamodel.annotation.JmixEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Object of the donor or receiver group that a link is limited to.
 */
@JmixEntity
@Table(schema = "alloc", name = "OBJECT_LINK_MEMBER", indexes = {
        @Index(name = "IDX_OBJECT_LINK_MEMBER_LINK_ID", columnList = "LINK_ID"),
        @Index(name = "IDX_OBJECT_LINK_MEMBER_OBJECT_ID", columnList = "OBJECT_ID")
}, uniqueConstraints = @UniqueConstraint(name = "UK_OBJECT_LINK_MEMBER", columnNames = {"LINK_ID", "SIDE", "OBJECT_ID"}))
@Entity
public class ObjectLinkMember {
    @JmixGeneratedValue
    @Column(name = "ID", nullable = false)
    @Id
    private UUID id;

    @Version
    @Column(name = "VERSION", nullable = false)
    private Integer version;

    @OnDeleteInverse(DeletePolicy.CASCADE)
    @JoinColumn(name = "LINK_ID", nullable = false)
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private ObjectLink link;

    @Column(name = "SIDE", nullable = false, length = 8)
    private String side;

    @JoinColumn(name = "OBJECT_ID", nullable = false)
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private AllocObject allocObject;

    @Column(name = "WEIGHT_PCT", precision = 9, scale = 4)
    private BigDecimal weightPct;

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

    public ObjectLink getLink() {
        return link;
    }

    public void setLink(ObjectLink link) {
        this.link = link;
    }

    public AllocObject getAllocObject() {
        return allocObject;
    }

    public void setAllocObject(AllocObject allocObject) {
        this.allocObject = allocObject;
    }

    public BigDecimal getWeightPct() {
        return weightPct;
    }

    public void setWeightPct(BigDecimal weightPct) {
        this.weightPct = weightPct;
    }

    public LinkSide getSide() {
        return side == null ? null : LinkSide.fromId(side);
    }

    public void setSide(LinkSide side) {
        this.side = side == null ? null : side.getId();
    }
}
