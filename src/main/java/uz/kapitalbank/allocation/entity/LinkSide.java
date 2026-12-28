package uz.kapitalbank.allocation.entity;

import io.jmix.core.metamodel.datatype.EnumClass;
import org.jspecify.annotations.Nullable;

public enum LinkSide implements EnumClass<String> {
    FROM("FROM"),
    TO("TO");

    private final String id;

    LinkSide(String id) {
        this.id = id;
    }

    @Override
    public String getId() {
        return id;
    }

    @Nullable
    public static LinkSide fromId(String id) {
        for (LinkSide value : LinkSide.values()) {
            if (value.getId().equals(id)) {
                return value;
            }
        }
        return null;
    }
}
