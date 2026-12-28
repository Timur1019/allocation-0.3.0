package uz.kapitalbank.allocation.metric;

import io.jmix.core.Messages;
import io.jmix.core.UnconstrainedDataManager;
import org.springframework.stereotype.Service;
import uz.kapitalbank.allocation.entity.CalcKind;
import uz.kapitalbank.allocation.entity.Metric;

import org.jspecify.annotations.Nullable;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Resolves and validates the metrics a formula metric refers to.
 */
@Service
public class MetricDependencies {

    private final UnconstrainedDataManager dataManager;
    private final Messages messages;
    private final MetricVersions metricVersions;

    public MetricDependencies(UnconstrainedDataManager dataManager, Messages messages, MetricVersions metricVersions) {
        this.dataManager = dataManager;
        this.messages = messages;
        this.metricVersions = metricVersions;
    }

    /**
     * @return metrics referred to by the formula of the metric, by code
     * @throws MetricConfigException when the formula is invalid, refers to an unknown metric,
     *                               to a metric of another granularity or to itself through a cycle
     */
    public Map<String, Metric> resolve(Metric metric) {
        return resolve(metric, null);
    }

    /**
     * @param formulasOn date whose versions of queries and formulas the dependencies take,
     *                   or {@code null} for their current texts
     * @return metrics referred to by the formula of the metric, by code
     * @throws MetricConfigException when the formula is invalid, refers to an unknown metric,
     *                               to a metric of another granularity or to itself through a cycle
     */
    public Map<String, Metric> resolve(Metric metric, @Nullable LocalDate formulasOn) {
        Map<String, Metric> direct = directDependencies(metric, formulasOn);
        checkNoCycle(metric, new LinkedHashSet<>(List.of(metric.getMetricCode())), formulasOn);
        return direct;
    }

    /**
     * @param formulasOn date whose versions of queries and formulas the dependencies take
     * @return metrics the metric depends on, directly or not, ordered so that each one follows its own dependencies
     */
    public List<Metric> calculationOrder(Metric metric, LocalDate formulasOn) {
        resolve(metric, formulasOn);
        List<Metric> order = new ArrayList<>();
        collect(metric, order, formulasOn);
        order.remove(order.size() - 1);
        return order;
    }

    /**
     * @return codes of formula metrics that refer to the metric code
     */
    public List<String> dependentCodes(String metricCode) {
        return dataManager.load(Metric.class)
                .query("select e from Metric e where e.calcKind = :kind")
                .parameter("kind", CalcKind.FORMULA.getId())
                .list()
                .stream()
                .filter(metric -> refersTo(metric, metricCode))
                .map(Metric::getMetricCode)
                .toList();
    }

    private static boolean refersTo(Metric formulaMetric, String metricCode) {
        try {
            return FormulaExpression.parse(formulaMetric.getFormula()).metricCodes().contains(metricCode);
        } catch (FormulaSyntaxException e) {
            return false;
        }
    }

    private void collect(Metric metric, List<Metric> order, LocalDate formulasOn) {
        if (metric.getCalcKind() == CalcKind.FORMULA) {
            directDependencies(metric, formulasOn).values()
                    .forEach(dependency -> collect(dependency, order, formulasOn));
        }
        if (order.stream().noneMatch(added -> Objects.equals(added.getMetricCode(), metric.getMetricCode()))) {
            order.add(metric);
        }
    }

    private void checkNoCycle(Metric metric, Set<String> path, @Nullable LocalDate formulasOn) {
        if (metric.getCalcKind() != CalcKind.FORMULA) {
            return;
        }
        for (Metric dependency : directDependencies(metric, formulasOn).values()) {
            if (!path.add(dependency.getMetricCode())) {
                throw new MetricConfigException(message("formulaCycle", String.join(" → ", path)
                        + " → " + dependency.getMetricCode()));
            }
            checkNoCycle(dependency, path, formulasOn);
            path.remove(dependency.getMetricCode());
        }
    }

    private Map<String, Metric> directDependencies(Metric metric, @Nullable LocalDate formulasOn) {
        if (metric.getCalcKind() != CalcKind.FORMULA) {
            return Map.of();
        }
        FormulaExpression expression;
        try {
            expression = FormulaExpression.parse(metric.getFormula());
        } catch (FormulaSyntaxException e) {
            throw new MetricConfigException(message("formulaSyntax", e.getPosition()));
        }
        if (expression.metricCodes().isEmpty()) {
            throw new MetricConfigException(message("formulaNoMetrics"));
        }
        Map<String, Metric> dependencies = new LinkedHashMap<>();
        for (String code : expression.metricCodes()) {
            Metric dependency = dataManager.load(Metric.class)
                    .query("select e from Metric e where e.metricCode = :code")
                    .parameter("code", code)
                    .optional()
                    .orElseThrow(() -> new MetricConfigException(message("formulaUnknownMetric", code)));
            if (dependency.getGrain() != metric.getGrain()) {
                throw new MetricConfigException(message("formulaGrainMismatch", code));
            }
            dependencies.put(code, formulasOn == null ? dependency : metricVersions.asOf(dependency, formulasOn));
        }
        return dependencies;
    }

    private String message(String key, Object... args) {
        return messages.formatMessage(MetricDependencies.class, key, args);
    }
}
