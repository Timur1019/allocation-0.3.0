package uz.kapitalbank.allocation.service;

import io.jmix.core.DataManager;
import io.jmix.core.FetchPlan;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import uz.kapitalbank.allocation.entity.ObjectLink;
import uz.kapitalbank.allocation.entity.WeightMode;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Checks that the links of a donor distribute exactly 100 % of its amount.
 * <p>
 * A donor object is covered both by its own links and by the links of every group it belongs to. Equal and proportional metric weights count
 * as 100 %; weights taken as stated are not counted.
 */
@Service
public class DonorControlService {

    private static final BigDecimal FULL = BigDecimal.valueOf(100);

    private final DataManager dataManager;
    private final ObjectGroupHierarchy hierarchy;

    public DonorControlService(DataManager dataManager, ObjectGroupHierarchy hierarchy) {
        this.dataManager = dataManager;
        this.hierarchy = hierarchy;
    }

    /**
     * @return control of the donor of every link active on the date, by link id
     */
    public Map<UUID, DonorControl> byLink(LocalDate date) {
        List<ObjectLink> links = activeLinks(date);
        Map<UUID, BigDecimal> weightByDonor = weightByDonor(links, null);
        Map<UUID, DonorControl> result = new HashMap<>();
        for (ObjectLink link : links) {
            result.put(link.getId(), new DonorControl(total(donorScope(link), weightByDonor)));
        }
        return result;
    }

    /**
     * @param link link being edited, saved or not; its stored version is ignored
     * @return control of the link donor on the date, with the link itself included
     */
    public DonorControl forLink(ObjectLink link, LocalDate date) {
        Map<UUID, BigDecimal> weightByDonor = weightByDonor(activeLinks(date), link.getId());
        return new DonorControl(total(donorScope(link), weightByDonor).add(weight(link)));
    }

    private List<ObjectLink> activeLinks(LocalDate date) {
        return dataManager.load(ObjectLink.class)
                .query("select e from ObjectLink e where e.startDate <= :date and (e.endDate is null or e.endDate >= :date)")
                .parameter("date", date)
                .fetchPlan(plan -> plan.addFetchPlan(FetchPlan.BASE)
                        .add("fromGroup", FetchPlan.INSTANCE_NAME)
                        .add("fromObject", object -> object.addFetchPlan(FetchPlan.INSTANCE_NAME)
                                .add("objectGroup", FetchPlan.INSTANCE_NAME)))
                .list();
    }

    private static Map<UUID, BigDecimal> weightByDonor(List<ObjectLink> links, @Nullable UUID excludedLinkId) {
        Map<UUID, BigDecimal> weights = new HashMap<>();
        for (ObjectLink link : links) {
            if (!link.getId().equals(excludedLinkId)) {
                weights.merge(donorId(link), weight(link), BigDecimal::add);
            }
        }
        return weights;
    }

    private Set<UUID> donorScope(ObjectLink link) {
        Set<UUID> scope = new HashSet<>();
        if (link.getFromObject() != null) {
            scope.add(link.getFromObject().getId());
            scope.addAll(hierarchy.withAncestors(link.getFromObject().getObjectGroup().getId()));
        } else if (link.getFromGroup() != null) {
            scope.addAll(hierarchy.withAncestors(link.getFromGroup().getId()));
        }
        return scope;
    }

    private static BigDecimal total(Set<UUID> scope, Map<UUID, BigDecimal> weightByDonor) {
        return scope.stream()
                .map(donorId -> weightByDonor.getOrDefault(donorId, BigDecimal.ZERO))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static UUID donorId(ObjectLink link) {
        return link.getFromObject() != null ? link.getFromObject().getId() : link.getFromGroup().getId();
    }

    private static BigDecimal weight(ObjectLink link) {
        WeightMode mode = link.getWeightMode();
        BigDecimal fixedPct = link.getWeightPct();
        if (mode == null || mode == WeightMode.NONE || mode.isTakenAsStated()) {
            return BigDecimal.ZERO;
        }
        if (mode == WeightMode.FIXED_PCT) {
            return fixedPct == null ? BigDecimal.ZERO : fixedPct;
        }
        return FULL;
    }
}
