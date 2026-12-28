package uz.kapitalbank.allocation.view;

import io.jmix.core.DataManager;
import io.jmix.core.LoadContext;
import io.jmix.core.entity.EntityValues;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;

/**
 * Loads tree rows so that every row found by a filter comes together with its ancestors
 * and stays reachable in the tree.
 */
@Component("alloc_TreeBranchLoader")
public class TreeBranchLoader {

    private final DataManager dataManager;

    public TreeBranchLoader(DataManager dataManager) {
        this.dataManager = dataManager;
    }

    /**
     * @param parentOf returns the parent of a row or {@code null} for a root
     * @param order    order of rows on one level
     * @return rows matching the context and all their ancestors
     */
    public <E> List<E> load(LoadContext<E> context, Function<E, E> parentOf, Comparator<E> order) {
        List<E> rows = new ArrayList<>(dataManager.loadList(context));
        Set<Object> loadedIds = new HashSet<>();
        rows.forEach(row -> loadedIds.add(EntityValues.getId(row)));
        Set<Object> missingIds = missingParentIds(rows, parentOf, loadedIds);
        Class<E> entityClass = context.getEntityMetaClass().getJavaClass();
        while (!missingIds.isEmpty()) {
            List<E> ancestors = dataManager.load(entityClass)
                    .ids(missingIds)
                    .fetchPlan(Objects.requireNonNull(context.getFetchPlan()))
                    .list();
            if (ancestors.isEmpty()) {
                break;
            }
            ancestors.forEach(row -> loadedIds.add(EntityValues.getId(row)));
            rows.addAll(ancestors);
            missingIds = missingParentIds(ancestors, parentOf, loadedIds);
        }
        rows.sort(order);
        return rows;
    }

    /**
     * @return {@code true} when the rows are only a part of the tree, so its branches are worth expanding
     */
    public <E> boolean isPartOfTree(LoadContext<E> context, List<E> rows) {
        String entityName = context.getEntityMetaClass().getName();
        Long total = dataManager.loadValue("select count(e) from " + entityName + " e", Long.class).one();
        return rows.size() < total;
    }

    private <E> Set<Object> missingParentIds(List<E> rows, Function<E, E> parentOf, Set<Object> loadedIds) {
        Set<Object> missing = new HashSet<>();
        for (E row : rows) {
            E parent = parentOf.apply(row);
            if (parent != null && !loadedIds.contains(EntityValues.getId(parent))) {
                missing.add(EntityValues.getId(parent));
            }
        }
        return missing;
    }
}
