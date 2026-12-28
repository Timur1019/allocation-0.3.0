package uz.kapitalbank.allocation.entity;

import io.jmix.core.metamodel.datatype.EnumClass;
import org.jspecify.annotations.Nullable;

public enum WeightMode implements EnumClass<String> {
    FIXED_PCT("FIXED_PCT"),
    EQUAL("EQUAL"),
    METRIC("METRIC"),
    METRIC_PCT("METRIC_PCT"),
    METRIC_SUM("METRIC_SUM"),
    FIXED_SUM("FIXED_SUM"),
    NONE("NONE");

    private final String id;

    WeightMode(String id) {
        this.id = id;
    }

    @Override
    public String getId() {
        return id;
    }

    public boolean usesMetric() {
        return this == METRIC || this == METRIC_PCT || this == METRIC_SUM;
    }

    /**
     * @return whether the weight is taken as stated, so the donor may give out less or more than its amount
     */
    public boolean isTakenAsStated() {
        return this == METRIC_PCT || this == METRIC_SUM || this == FIXED_SUM;
    }

    @Nullable
    public static WeightMode fromId(String id) {
        for (WeightMode value : WeightMode.values()) {
            if (value.getId().equals(id)) {
                return value;
            }
        }
        return null;
    }
}
