package uz.kapitalbank.allocation.entity;

import io.jmix.core.metamodel.datatype.EnumClass;
import org.jspecify.annotations.Nullable;

public enum LinkOrigin implements EnumClass<String> {
    MANUAL("MANUAL"),
    AUTO("AUTO");

    private final String id;

    LinkOrigin(String id) {
        this.id = id;
    }

    @Override
    public String getId() {
        return id;
    }

    @Nullable
    public static LinkOrigin fromId(String id) {
        for (LinkOrigin value : LinkOrigin.values()) {
            if (value.getId().equals(id)) {
                return value;
            }
        }
        return null;
    }
}
