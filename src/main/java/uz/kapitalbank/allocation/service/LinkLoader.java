package uz.kapitalbank.allocation.service;

import io.jmix.audit.EntityLog;
import io.jmix.core.DataManager;
import io.jmix.core.Messages;
import io.jmix.core.SaveContext;
import io.jmix.core.TimeSource;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import uz.kapitalbank.allocation.entity.AllocObject;
import uz.kapitalbank.allocation.entity.LinkLoad;
import uz.kapitalbank.allocation.entity.LinkOrigin;
import uz.kapitalbank.allocation.entity.ObjectLink;
import uz.kapitalbank.allocation.integration.DataSourceCatalog;
import uz.kapitalbank.allocation.integration.SqlQuery;
import uz.kapitalbank.allocation.integration.SqlQueryException;
import uz.kapitalbank.allocation.integration.SqlQueryResult;
import uz.kapitalbank.allocation.integration.SqlQueryRunner;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Keeps the automatic object links of a {@link LinkLoad} in line with the rows returned by its query:
 * one link per pair of donor and receiver codes.
 */
@Service
public class LinkLoader {

    public static final int PREVIEW_ROWS = 100;
    public static final String FROM_COLUMN = "from_code";
    public static final String TO_COLUMN = "to_code";
    static final String STATUS_SUCCESS = "SUCCESS";
    static final String STATUS_FAILED = "FAILED";

    private final SqlQueryRunner sqlQueryRunner;
    private final DataManager dataManager;
    private final ObjectGroupHierarchy hierarchy;
    private final TimeSource timeSource;
    private final Messages messages;
    private final EntityLog entityLog;

    public LinkLoader(SqlQueryRunner sqlQueryRunner, DataManager dataManager, ObjectGroupHierarchy hierarchy,
                      TimeSource timeSource, Messages messages, EntityLog entityLog) {
        this.sqlQueryRunner = sqlQueryRunner;
        this.dataManager = dataManager;
        this.hierarchy = hierarchy;
        this.timeSource = timeSource;
        this.messages = messages;
        this.entityLog = entityLog;
    }

    /**
     * Runs the query of the edited load and reports what would change, without saving anything.
     *
     * @throws SqlQueryException when the query fails or lacks the mandatory columns
     */
    public LinkLoadResult preview(LinkLoad load) {
        return sync(load, SqlQuery.CHECK_TIMEOUT, false);
    }

    /**
     * Applies the stored query: creates links for new pairs, closes links of missing pairs, brings the weight
     * of existing links in line with the load and reopens links of returned pairs. The changes are not written
     * to the entity log.
     *
     * @throws SqlQueryException when the query fails or lacks the mandatory columns
     */
    public LinkLoadResult load(LinkLoad load) {
        LinkLoad reloaded = dataManager.load(LinkLoad.class).id(load.getId())
                .fetchPlan(plan -> plan.addFetchPlan("_base").add("linkType", "_base").add("fromGroup", "_base")
                        .add("toGroup", "_base").add("weightMetric", "_base"))
                .one();
        entityLog.processLoggingForCurrentThread(false);
        try {
            LinkLoadResult result = sync(reloaded, SqlQuery.RUN_TIMEOUT, true);
            markSync(reloaded, STATUS_SUCCESS);
            return result;
        } catch (RuntimeException e) {
            markSync(reloaded, STATUS_FAILED);
            throw e;
        } finally {
            entityLog.processLoggingForCurrentThread(true);
        }
    }

    private LinkLoadResult sync(LinkLoad load, Duration timeout, boolean apply) {
        SqlQueryResult result = sqlQueryRunner.run(
                new SqlQuery(DataSourceCatalog.STARROCKS_SOURCE, load.getLoadSql(), Map.of(), timeout, 0));
        requireMandatoryColumns(result);
        LocalDate today = timeSource.now().toLocalDate();
        CodeIndex donors = codeIndex(load.getFromGroup().getId());
        CodeIndex receivers = codeIndex(load.getToGroup().getId());
        Map<Pair, ObjectLink> existing = loadLinks(load);
        LocalDate newLinkStart = existing.isEmpty() && load.getStartDate() != null ? load.getStartDate() : today;
        Set<Pair> foreignPairs = pairsOfOtherLinks(load, today);
        Counters counters = new Counters();
        List<LinkLoadResult.PreviewRow> preview = new ArrayList<>();
        List<Object> toSave = new ArrayList<>();
        Set<Pair> seen = new HashSet<>();

        for (Map<String, Object> row : result.rows()) {
            String fromCode = text(row.get(FROM_COLUMN));
            String toCode = text(row.get(TO_COLUMN));
            AllocObject donor = donors.unique(fromCode);
            AllocObject receiver = receivers.unique(toCode);
            String error = rowError(fromCode, toCode, donors, receivers);
            Pair pair = error == null ? new Pair(donor.getId(), receiver.getId()) : null;
            if (pair != null && !seen.add(pair)) {
                error = "duplicatePair";
            } else if (pair != null && foreignPairs.contains(pair)) {
                error = "manualLinkExists";
            }
            ObjectLink link = pair == null ? null : existing.get(pair);
            if (error != null) {
                counters.errors++;
                addPreview(preview, ObjectLoadAction.ERROR, fromCode, toCode, message(error));
            } else if (link == null) {
                toSave.add(newLink(load, donor, receiver, newLinkStart));
                counters.created++;
                addPreview(preview, ObjectLoadAction.CREATE, fromCode, toCode, null);
            } else if (link.getEndDate() != null) {
                if (link.getEndDate().isBefore(today.minusDays(1))) {
                    toSave.add(newLink(load, donor, receiver, today));
                } else {
                    link.setEndDate(null);
                    applyWeight(load, link);
                    toSave.add(link);
                }
                counters.reopened++;
                addPreview(preview, ObjectLoadAction.REOPEN, fromCode, toCode, null);
            } else if (weightDiffers(load, link)) {
                applyWeight(load, link);
                toSave.add(link);
                counters.updated++;
                addPreview(preview, ObjectLoadAction.UPDATE, fromCode, toCode, null);
            }
        }
        for (Map.Entry<Pair, ObjectLink> entry : existing.entrySet()) {
            ObjectLink link = entry.getValue();
            LocalDate yesterday = today.minusDays(1);
            LocalDate closeDate = yesterday.isBefore(link.getStartDate()) ? link.getStartDate() : yesterday;
            if (!seen.contains(entry.getKey()) && !isClosed(link, today) && !closeDate.equals(link.getEndDate())) {
                link.setEndDate(closeDate);
                toSave.add(link);
                counters.closed++;
                addPreview(preview, ObjectLoadAction.CLOSE, link.getFromObject().getObjectCode(),
                        link.getToObject().getObjectCode(), null);
            }
        }
        if (apply && !toSave.isEmpty()) {
            dataManager.save(new SaveContext().saving(toSave));
        }
        return new LinkLoadResult(result.rows().size(), counters.created, counters.updated, counters.closed,
                counters.reopened, counters.errors, preview, result.executedSql());
    }

    private ObjectLink newLink(LinkLoad load, AllocObject donor, AllocObject receiver, LocalDate startDate) {
        ObjectLink link = dataManager.create(ObjectLink.class);
        link.setOrigin(LinkOrigin.AUTO);
        link.setLinkLoad(load);
        link.setFromObject(donor);
        link.setToObject(receiver);
        link.setStartDate(startDate);
        applyWeight(load, link);
        return link;
    }

    private void requireMandatoryColumns(SqlQueryResult result) {
        List<String> missing = Stream.of(FROM_COLUMN, TO_COLUMN)
                .filter(column -> !result.columns().contains(column))
                .toList();
        if (!missing.isEmpty()) {
            throw new SqlQueryException(
                    messages.formatMessage(LinkLoader.class, "missingColumns", String.join(", ", missing)));
        }
    }

    @Nullable
    private static String rowError(@Nullable String fromCode, @Nullable String toCode, CodeIndex donors,
                                   CodeIndex receivers) {
        if (!StringUtils.hasText(fromCode) || !StringUtils.hasText(toCode)) {
            return "emptyCode";
        }
        if (donors.isAmbiguous(fromCode) || receivers.isAmbiguous(toCode)) {
            return "ambiguousCode";
        }
        AllocObject donor = donors.unique(fromCode);
        AllocObject receiver = receivers.unique(toCode);
        if (donor == null) {
            return "donorNotFound";
        }
        if (receiver == null) {
            return "receiverNotFound";
        }
        return donor.equals(receiver) ? "donorEqualsReceiver" : null;
    }

    private CodeIndex codeIndex(UUID groupId) {
        List<AllocObject> objects = dataManager.load(AllocObject.class)
                .query("select e from AllocObject e where e.objectGroup.id in :groups")
                .parameter("groups", hierarchy.withDescendants(groupId))
                .list();
        return new CodeIndex(objects.stream().collect(Collectors.groupingBy(AllocObject::getObjectCode)));
    }

    private Map<Pair, ObjectLink> loadLinks(LinkLoad load) {
        Map<Pair, ObjectLink> links = new HashMap<>();
        if (load.getVersion() == null) {
            return links;
        }
        dataManager.load(ObjectLink.class)
                .query("select e from ObjectLink e where e.linkLoad = :load order by e.startDate")
                .parameter("load", load)
                .fetchPlan(plan -> plan.addFetchPlan("_base").add("fromObject", "_base").add("toObject", "_base")
                        .add("linkType", "_instance_name").add("weightMetric", "_instance_name"))
                .list()
                .forEach(link -> links.put(new Pair(link.getFromObject().getId(), link.getToObject().getId()), link));
        return links;
    }

    private Set<Pair> pairsOfOtherLinks(LinkLoad load, LocalDate today) {
        return dataManager.load(ObjectLink.class)
                .query("select e from ObjectLink e where e.fromObject is not null"
                        + " and e.toObject is not null and (e.endDate is null or e.endDate >= :today)")
                .parameter("today", today)
                .fetchPlan(plan -> plan.add("fromObject", "_instance_name").add("toObject", "_instance_name")
                        .add("linkLoad", "_instance_name"))
                .list()
                .stream()
                .filter(link -> !load.equals(link.getLinkLoad()))
                .map(link -> new Pair(link.getFromObject().getId(), link.getToObject().getId()))
                .collect(Collectors.toSet());
    }

    private static void applyWeight(LinkLoad load, ObjectLink link) {
        link.setLinkType(load.getLinkType());
        link.setWeightMode(load.getWeightMode());
        link.setWeightPct(load.getWeightPct());
        link.setWeightAmount(load.getWeightAmount());
        link.setWeightMetric(load.getWeightMetric());
    }

    private static boolean weightDiffers(LinkLoad load, ObjectLink link) {
        return !Objects.equals(load.getLinkType(), link.getLinkType())
                || load.getWeightMode() != link.getWeightMode()
                || !sameNumber(load.getWeightPct(), link.getWeightPct())
                || !sameNumber(load.getWeightAmount(), link.getWeightAmount())
                || !Objects.equals(load.getWeightMetric(), link.getWeightMetric());
    }

    private static boolean sameNumber(@Nullable BigDecimal left, @Nullable BigDecimal right) {
        return left == null ? right == null : right != null && left.compareTo(right) == 0;
    }

    private void markSync(LinkLoad load, String status) {
        load.setLastSyncAt(timeSource.now().toLocalDateTime());
        load.setLastSyncStatus(status);
        dataManager.saveWithoutReload(load);
    }

    private String message(String key) {
        return messages.getMessage(LinkLoader.class, key);
    }

    private static boolean isClosed(ObjectLink link, LocalDate today) {
        return link.getEndDate() != null && link.getEndDate().isBefore(today);
    }

    private static void addPreview(List<LinkLoadResult.PreviewRow> preview, ObjectLoadAction action,
                                   @Nullable String fromCode, @Nullable String toCode, @Nullable String message) {
        if (preview.size() < PREVIEW_ROWS) {
            preview.add(new LinkLoadResult.PreviewRow(action, fromCode, toCode, message));
        }
    }

    @Nullable
    private static String text(@Nullable Object value) {
        return value == null ? null : value.toString().trim();
    }

    private static final class Counters {
        int created;
        int updated;
        int closed;
        int reopened;
        int errors;
    }

    private record Pair(UUID donorId, UUID receiverId) {
    }

    private record CodeIndex(Map<String, List<AllocObject>> byCode) {

        @Nullable
        AllocObject unique(@Nullable String code) {
            List<AllocObject> objects = byCode.get(code);
            return objects != null && objects.size() == 1 ? objects.getFirst() : null;
        }

        boolean isAmbiguous(@Nullable String code) {
            List<AllocObject> objects = byCode.get(code);
            return objects != null && objects.size() > 1;
        }
    }
}
