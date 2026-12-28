package uz.kapitalbank.allocation.view;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.server.ServiceInitEvent;
import com.vaadin.flow.server.VaadinServiceInitListener;
import io.jmix.core.MetadataTools;
import io.jmix.core.entity.EntityValues;
import io.jmix.core.metamodel.model.MetaClass;
import io.jmix.core.metamodel.model.MetaProperty;
import io.jmix.flowui.component.ListDataComponent;
import io.jmix.flowui.data.EntityDataUnit;
import org.jspecify.annotations.Nullable;

import java.util.Objects;
import java.util.stream.Stream;

/**
 * Applies the common width rule to the tables of every opened page: a column takes the width of its content,
 * a column with long text is 420 px wide, takes the free space and shows the full text in a tooltip.
 */
@org.springframework.stereotype.Component("alloc_ColumnWidthRule")
public class ColumnWidthRule implements VaadinServiceInitListener {

    static final String LONG_TEXT_WIDTH = "420px";
    static final int LONG_TEXT_LENGTH = 256;

    private final MetadataTools metadataTools;

    public ColumnWidthRule(MetadataTools metadataTools) {
        this.metadataTools = metadataTools;
    }

    @Override
    public void serviceInit(ServiceInitEvent event) {
        event.getSource().addUIInitListener(uiInit -> uiInit.getUI().addAfterNavigationListener(
                navigation -> grids(uiInit.getUI()).forEach(this::apply)));
    }

    private static Stream<Grid<?>> grids(Component root) {
        Stream<Grid<?>> own = root instanceof Grid<?> grid ? Stream.of(grid) : Stream.empty();
        return Stream.concat(own, root.getChildren().flatMap(ColumnWidthRule::grids));
    }

    private void apply(Grid<?> grid) {
        MetaClass metaClass = metaClassOf(grid);
        for (Grid.Column<?> column : grid.getColumns()) {
            if (column.getWidth() != null) {
                continue;
            }
            MetaProperty property = metaClass == null || column.getKey() == null
                    ? null : metaClass.findProperty(column.getKey());
            if (property != null && isLongText(property)) {
                widen(column, property.getName());
            } else {
                column.setAutoWidth(true);
                column.setFlexGrow(0);
            }
        }
    }

    private static <T> void widen(Grid.Column<T> column, String propertyName) {
        column.setWidth(LONG_TEXT_WIDTH);
        column.setFlexGrow(1);
        column.setTooltipGenerator(item -> Objects.toString(EntityValues.getValue(item, propertyName), ""));
    }

    private boolean isLongText(MetaProperty property) {
        if (!String.class.equals(property.getJavaType())) {
            return false;
        }
        Object length = property.getAnnotations().get(MetadataTools.LENGTH_ANN_NAME);
        return metadataTools.isLob(property) || length instanceof Integer limit && limit >= LONG_TEXT_LENGTH;
    }

    @Nullable
    private static MetaClass metaClassOf(Grid<?> grid) {
        return grid instanceof ListDataComponent<?> listComponent
                && listComponent.getItems() instanceof EntityDataUnit unit ? unit.getEntityMetaClass() : null;
    }
}
