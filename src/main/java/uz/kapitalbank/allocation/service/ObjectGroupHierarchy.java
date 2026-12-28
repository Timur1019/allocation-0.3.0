package uz.kapitalbank.allocation.service;

import io.jmix.core.DataManager;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Navigation over the tree of object groups.
 */
@Service
public class ObjectGroupHierarchy {

    private final DataManager dataManager;

    public ObjectGroupHierarchy(DataManager dataManager) {
        this.dataManager = dataManager;
    }

    /**
     * @return the group id followed by ids of its parents up to the root
     */
    public List<UUID> withAncestors(UUID groupId) {
        Map<UUID, UUID> parents = parents();
        List<UUID> chain = new ArrayList<>();
        UUID current = groupId;
        while (current != null && !chain.contains(current)) {
            chain.add(current);
            current = parents.get(current);
        }
        return chain;
    }

    /**
     * @return the group id and ids of all nested groups
     */
    public Set<UUID> withDescendants(UUID groupId) {
        return descendants(groupId, children());
    }

    /**
     * @return for each group id, the id itself and ids of all its nested groups
     */
    public Map<UUID, Set<UUID>> withDescendants(Collection<UUID> groupIds) {
        Map<UUID, List<UUID>> children = children();
        Map<UUID, Set<UUID>> result = new HashMap<>();
        groupIds.forEach(groupId -> result.put(groupId, descendants(groupId, children)));
        return result;
    }

    private Map<UUID, List<UUID>> children() {
        Map<UUID, List<UUID>> children = new HashMap<>();
        parents().forEach((child, parent) -> {
            if (parent != null) {
                children.computeIfAbsent(parent, key -> new ArrayList<>()).add(child);
            }
        });
        return children;
    }

    private static Set<UUID> descendants(UUID groupId, Map<UUID, List<UUID>> children) {
        Set<UUID> result = new HashSet<>();
        List<UUID> queue = new ArrayList<>(List.of(groupId));
        while (!queue.isEmpty()) {
            UUID current = queue.removeLast();
            if (result.add(current)) {
                queue.addAll(children.getOrDefault(current, List.of()));
            }
        }
        return result;
    }

    /**
     * @return number of objects of the group and nested groups that are active on the date
     */
    public long countActiveObjects(UUID groupId, LocalDate date) {
        return dataManager.loadValue("""
                        select count(e) from AllocObject e
                        where e.objectGroup.id in :groupIds
                          and e.startDate <= :date and (e.endDate is null or e.endDate >= :date)""", Long.class)
                .parameter("groupIds", withDescendants(groupId))
                .parameter("date", date)
                .one();
    }

    /**
     * @return number of objects directly in each group, groups without objects are absent
     */
    public Map<UUID, Long> objectCounts() {
        Map<UUID, Long> counts = new HashMap<>();
        dataManager.loadValues("select e.objectGroup.id, count(e) from AllocObject e group by e.objectGroup.id")
                .properties("groupId", "objectCount")
                .list()
                .forEach(row -> counts.put(row.getValue("groupId"), row.getValue("objectCount")));
        return counts;
    }

    /**
     * @return name of the object kind of each group: its own or the one of the nearest parent that has it;
     * groups without a kind are absent
     */
    public Map<UUID, String> kindNames() {
        Map<UUID, UUID> parents = new HashMap<>();
        Map<UUID, String> own = new HashMap<>();
        dataManager.loadValues("select e.id, p.id, k.name from ObjectGroup e left join e.parent p left join e.objectKind k")
                .properties("id", "parentId", "kindName")
                .list()
                .forEach(row -> {
                    parents.put(row.getValue("id"), row.getValue("parentId"));
                    if (row.getValue("kindName") != null) {
                        own.put(row.getValue("id"), row.getValue("kindName"));
                    }
                });
        Map<UUID, String> result = new HashMap<>();
        for (UUID groupId : parents.keySet()) {
            Set<UUID> visited = new HashSet<>();
            UUID current = groupId;
            while (current != null && visited.add(current) && !own.containsKey(current)) {
                current = parents.get(current);
            }
            if (current != null && own.containsKey(current)) {
                result.put(groupId, own.get(current));
            }
        }
        return result;
    }

    private Map<UUID, UUID> parents() {
        Map<UUID, UUID> parents = new HashMap<>();
        dataManager.loadValues("select e.id, p.id from ObjectGroup e left join e.parent p")
                .properties("id", "parentId")
                .list()
                .forEach(row -> parents.put(row.getValue("id"), row.getValue("parentId")));
        return parents;
    }
}
