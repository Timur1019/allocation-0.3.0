package uz.kapitalbank.allocation.service;

import io.jmix.core.DataManager;
import io.jmix.core.entity.KeyValueEntity;
import org.springframework.stereotype.Component;
import uz.kapitalbank.allocation.entity.LinkSide;
import uz.kapitalbank.allocation.entity.ObjectLink;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Counts the objects that give their amounts through links.
 */
@Component
public class DonorCounter {

    private final DataManager dataManager;
    private final ObjectGroupHierarchy hierarchy;

    public DonorCounter(DataManager dataManager, ObjectGroupHierarchy hierarchy) {
        this.dataManager = dataManager;
        this.hierarchy = hierarchy;
    }

    /**
     * @param byLink number of donor objects of each link, by link id
     * @param byKind number of distinct donor objects of all the links by the name of their object kind;
     *               objects without a kind are counted under an empty name
     */
    public record Counts(Map<UUID, Integer> byLink, Map<String, Long> byKind) {
    }

    /**
     * Counts the donors active on the date: the donor object of a link, the chosen donors of a group link
     * or every object of the donor group with nested groups.
     */
    public Counts count(Collection<ObjectLink> links, LocalDate date) {
        Map<UUID, Set<UUID>> groupsByLink = new HashMap<>();
        Set<UUID> groupIds = new HashSet<>();
        Set<UUID> objectIds = new HashSet<>();
        Map<UUID, Set<UUID>> nestedByGroup = hierarchy.withDescendants(links.stream()
                .filter(link -> link.getFromObject() == null && link.getFromGroup() != null)
                .map(link -> link.getFromGroup().getId())
                .collect(Collectors.toSet()));
        for (ObjectLink link : links) {
            if (link.getFromObject() != null) {
                objectIds.add(link.getFromObject().getId());
            } else if (link.getFromGroup() != null) {
                Set<UUID> nested = nestedByGroup.get(link.getFromGroup().getId());
                groupsByLink.put(link.getId(), nested);
                groupIds.addAll(nested);
            }
        }
        Map<UUID, Set<UUID>> chosenByLink = chosenDonors(groupsByLink.keySet());
        List<KeyValueEntity> objects = new ArrayList<>();
        if (!groupIds.isEmpty()) {
            objects.addAll(activeObjects("e.objectGroup.id in :ids", groupIds, date));
        }
        if (!objectIds.isEmpty()) {
            objects.addAll(activeObjects("e.id in :ids", objectIds, date));
        }
        Map<UUID, String> groupKinds = hierarchy.kindNames();
        Map<UUID, UUID> groupByObject = new HashMap<>();
        Map<UUID, String> kindByObject = new HashMap<>();
        for (KeyValueEntity object : objects) {
            UUID groupId = object.getValue("groupId");
            String ownKind = object.getValue("kindName");
            groupByObject.put(object.getValue("id"), groupId);
            kindByObject.put(object.getValue("id"), ownKind != null ? ownKind : groupKinds.getOrDefault(groupId, ""));
        }

        Map<UUID, Integer> byLink = new HashMap<>();
        Set<UUID> allDonors = new HashSet<>();
        for (ObjectLink link : links) {
            Set<UUID> donors = new HashSet<>();
            if (link.getFromObject() != null) {
                if (groupByObject.containsKey(link.getFromObject().getId())) {
                    donors.add(link.getFromObject().getId());
                }
            } else if (link.getFromGroup() != null) {
                Set<UUID> linkGroups = groupsByLink.get(link.getId());
                Set<UUID> chosen = chosenByLink.get(link.getId());
                groupByObject.forEach((objectId, groupId) -> {
                    if (linkGroups.contains(groupId) && (chosen == null || chosen.contains(objectId))) {
                        donors.add(objectId);
                    }
                });
            }
            byLink.put(link.getId(), donors.size());
            allDonors.addAll(donors);
        }
        Map<String, Long> byKind = new TreeMap<>();
        allDonors.forEach(objectId -> byKind.merge(kindByObject.get(objectId), 1L, Long::sum));
        return new Counts(byLink, byKind);
    }

    private Map<UUID, Set<UUID>> chosenDonors(Set<UUID> linkIds) {
        Map<UUID, Set<UUID>> chosen = new HashMap<>();
        if (linkIds.isEmpty()) {
            return chosen;
        }
        dataManager.loadValues("select e.link.id, e.allocObject.id from ObjectLinkMember e"
                        + " where e.link.id in :linkIds and e.side = :side")
                .properties("linkId", "objectId")
                .parameter("linkIds", linkIds)
                .parameter("side", LinkSide.FROM.getId())
                .list()
                .forEach(row -> chosen.computeIfAbsent(row.getValue("linkId"), key -> new HashSet<>())
                        .add(row.getValue("objectId")));
        return chosen;
    }

    private List<KeyValueEntity> activeObjects(String scope, Set<UUID> ids, LocalDate date) {
        return dataManager.loadValues("select e.id, e.objectGroup.id, k.name from AllocObject e"
                        + " left join e.objectKind k where " + scope
                        + " and e.startDate <= :date and (e.endDate is null or e.endDate >= :date)")
                .properties("id", "groupId", "kindName")
                .parameter("ids", ids)
                .parameter("date", date)
                .list();
    }
}
