package uz.kapitalbank.allocation.entity;

import io.jmix.core.metamodel.datatype.EnumClass;
import org.jspecify.annotations.Nullable;

public enum QueryOwnerType implements EnumClass<String> {
    METRIC("METRIC"),
    OBJECT_GROUP("OBJECT_GROUP"),
    LINK_LOAD("LINK_LOAD");

    private final String id;

    QueryOwnerType(String id) {
        this.id = id;
    }

    @Override
    public String getId() {
        return id;
    }

    @Nullable
    public static QueryOwnerType fromId(String id) {
        for (QueryOwnerType value : QueryOwnerType.values()) {
            if (value.getId().equals(id)) {
                return value;
            }
        }
        return null;
    }
}
