package uz.kapitalbank.allocation.metric;

import io.jmix.core.UnconstrainedDataManager;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import uz.kapitalbank.allocation.entity.CalcKind;
import uz.kapitalbank.allocation.entity.Metric;
import uz.kapitalbank.allocation.entity.QueryOwnerType;
import uz.kapitalbank.allocation.entity.QueryVersion;

import java.time.LocalDate;
import java.util.List;

/**
 * Gives a metric the query and the formula it had on a date.
 */
@Component
public class MetricVersions {

    private final UnconstrainedDataManager dataManager;

    public MetricVersions(UnconstrainedDataManager dataManager) {
        this.dataManager = dataManager;
    }

    /**
     * Replaces the query and the formula of the instance by the version in force on the date; a date before
     * the first version takes the first one. A version that holds only a query or only a formula also sets
     * the way of calculation. The instance is not saved and must not be saved afterwards.
     *
     * @return the same instance
     */
    public Metric asOf(Metric metric, LocalDate date) {
        List<QueryVersion> oldestFirst = dataManager.load(QueryVersion.class)
                .query("select e from QueryVersion e where e.ownerType = :ownerType and e.ownerId = :ownerId"
                        + " order by e.validFrom, e.versionNo")
                .parameter("ownerType", QueryOwnerType.METRIC.getId())
                .parameter("ownerId", metric.getId())
                .list();
        if (oldestFirst.isEmpty()) {
            return metric;
        }
        QueryVersion inForce = oldestFirst.getFirst();
        for (QueryVersion version : oldestFirst) {
            if (!version.getValidFrom().isAfter(date)) {
                inForce = version;
            }
        }
        metric.setValueSql(inForce.getQueryText());
        metric.setFormula(inForce.getFormula());
        boolean hasQuery = StringUtils.hasText(inForce.getQueryText());
        boolean hasFormula = StringUtils.hasText(inForce.getFormula());
        if (hasQuery != hasFormula) {
            metric.setCalcKind(hasFormula ? CalcKind.FORMULA : CalcKind.SCRIPT);
        }
        return metric;
    }
}
