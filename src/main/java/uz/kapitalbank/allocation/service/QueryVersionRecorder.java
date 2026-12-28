package uz.kapitalbank.allocation.service;

import io.jmix.core.TimeSource;
import io.jmix.core.UnconstrainedDataManager;
import io.jmix.core.event.EntityChangedEvent;
import org.jspecify.annotations.Nullable;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import uz.kapitalbank.allocation.entity.LinkLoad;
import uz.kapitalbank.allocation.entity.Metric;
import uz.kapitalbank.allocation.entity.ObjectGroup;
import uz.kapitalbank.allocation.entity.QueryOwnerType;
import uz.kapitalbank.allocation.entity.QueryVersion;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * Keeps the history of queries, formulas and metric descriptions: every saved change of a metric, an object
 * group or a link load starts a new version from the current date and ends the previous one the day before.
 * Changes made within one day stay in one version.
 */
@Component
public class QueryVersionRecorder {

    private final UnconstrainedDataManager dataManager;
    private final TimeSource timeSource;

    public QueryVersionRecorder(UnconstrainedDataManager dataManager, TimeSource timeSource) {
        this.dataManager = dataManager;
        this.timeSource = timeSource;
    }

    @EventListener
    public void onMetricChanged(EntityChangedEvent<Metric> event) {
        UUID id = (UUID) event.getEntityId().getValue();
        if (isRecorded(event, "valueSql", "formula", "detailSql", "longDescription")) {
            dataManager.load(Metric.class).id(id).optional().ifPresent(metric -> record(QueryOwnerType.METRIC, id,
                    new Texts(metric.getValueSql(), metric.getFormula(), metric.getDetailSql(),
                            metric.getLongDescription())));
        }
        forgetDeleted(event, QueryOwnerType.METRIC, id);
    }

    @EventListener
    public void onObjectGroupChanged(EntityChangedEvent<ObjectGroup> event) {
        UUID id = (UUID) event.getEntityId().getValue();
        if (isRecorded(event, "loadSql", "detailSql")) {
            dataManager.load(ObjectGroup.class).id(id).optional().ifPresent(group -> record(
                    QueryOwnerType.OBJECT_GROUP, id, new Texts(group.getLoadSql(), null, group.getDetailSql(), null)));
        }
        forgetDeleted(event, QueryOwnerType.OBJECT_GROUP, id);
    }

    @EventListener
    public void onLinkLoadChanged(EntityChangedEvent<LinkLoad> event) {
        UUID id = (UUID) event.getEntityId().getValue();
        if (isRecorded(event, "loadSql", "detailSql")) {
            dataManager.load(LinkLoad.class).id(id).optional().ifPresent(linkLoad -> record(
                    QueryOwnerType.LINK_LOAD, id, new Texts(linkLoad.getLoadSql(), null, linkLoad.getDetailSql(), null)));
        }
        forgetDeleted(event, QueryOwnerType.LINK_LOAD, id);
    }

    private static boolean isRecorded(EntityChangedEvent<?> event, String... textProperties) {
        return event.getType() == EntityChangedEvent.Type.CREATED
                || event.getType() == EntityChangedEvent.Type.UPDATED
                && Stream.of(textProperties).anyMatch(event.getChanges()::isChanged);
    }

    private void forgetDeleted(EntityChangedEvent<?> event, QueryOwnerType ownerType, UUID ownerId) {
        if (event.getType() == EntityChangedEvent.Type.DELETED) {
            versions(ownerType, ownerId).forEach(dataManager::remove);
        }
    }

    private void record(QueryOwnerType ownerType, UUID ownerId, Texts texts) {
        LocalDate today = timeSource.now().toLocalDate();
        Optional<QueryVersion> latest = versions(ownerType, ownerId).stream().findFirst();
        if (latest.isEmpty() && texts.isEmpty()) {
            return;
        }
        QueryVersion current = latest.filter(version -> !version.getValidFrom().isBefore(today)).orElse(null);
        if (current == null) {
            latest.ifPresent(previous -> {
                previous.setValidTo(today.minusDays(1));
                dataManager.save(previous);
            });
            current = dataManager.create(QueryVersion.class);
            current.setOwnerType(ownerType);
            current.setOwnerId(ownerId);
            current.setVersionNo(latest.map(previous -> previous.getVersionNo() + 1).orElse(1));
            current.setValidFrom(today);
        }
        current.setQueryText(texts.query());
        current.setFormula(texts.formula());
        current.setDetailSql(texts.detailSql());
        current.setLongDescription(texts.longDescription());
        dataManager.save(current);
    }

    /**
     * Moves the start of a version and ends the previous version the day before.
     *
     * @throws IllegalArgumentException when the date is in the future, not after the start of the previous
     *                                  version or not before the start of the next one, or the version is gone
     */
    @Transactional
    public void moveStart(QueryVersion version, LocalDate validFrom) {
        List<QueryVersion> newestFirst = versions(version.getOwnerType(), version.getOwnerId());
        int index = newestFirst.indexOf(version);
        if (index < 0 || validFrom.isAfter(timeSource.now().toLocalDate())) {
            throw new IllegalArgumentException("Start of a version must be an existing version's date not in the future");
        }
        QueryVersion moved = newestFirst.get(index);
        QueryVersion next = index > 0 ? newestFirst.get(index - 1) : null;
        QueryVersion previous = index + 1 < newestFirst.size() ? newestFirst.get(index + 1) : null;
        if (previous != null && !validFrom.isAfter(previous.getValidFrom())
                || next != null && !validFrom.isBefore(next.getValidFrom())) {
            throw new IllegalArgumentException("Start of a version must stay between its neighbours");
        }
        moved.setValidFrom(validFrom);
        dataManager.save(moved);
        if (previous != null) {
            previous.setValidTo(validFrom.minusDays(1));
            dataManager.save(previous);
        }
    }

    private List<QueryVersion> versions(QueryOwnerType ownerType, UUID ownerId) {
        return dataManager.load(QueryVersion.class)
                .query("select e from QueryVersion e where e.ownerType = :ownerType and e.ownerId = :ownerId"
                        + " order by e.versionNo desc")
                .parameter("ownerType", ownerType.getId())
                .parameter("ownerId", ownerId)
                .list();
    }

    private record Texts(@Nullable String query, @Nullable String formula, @Nullable String detailSql,
                         @Nullable String longDescription) {

        boolean isEmpty() {
            return Stream.of(query, formula, detailSql, longDescription).noneMatch(StringUtils::hasText);
        }
    }
}
