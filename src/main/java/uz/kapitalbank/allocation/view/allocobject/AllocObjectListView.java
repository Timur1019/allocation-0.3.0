package uz.kapitalbank.allocation.view.allocobject;

import com.vaadin.flow.data.renderer.Renderer;
import com.vaadin.flow.data.renderer.TextRenderer;
import com.vaadin.flow.router.Route;
import io.jmix.core.MetadataTools;
import io.jmix.core.TimeSource;
import io.jmix.core.security.CurrentAuthentication;
import io.jmix.flowui.component.checkbox.JmixCheckbox;
import io.jmix.flowui.component.combobox.EntityComboBox;
import io.jmix.flowui.model.CollectionContainer;
import io.jmix.flowui.model.CollectionLoader;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Autowired;
import uz.kapitalbank.allocation.entity.ObjectGroup;
import uz.kapitalbank.allocation.service.ObjectGroupHierarchy;
import io.jmix.flowui.action.list.RemoveAction;
import io.jmix.flowui.component.grid.DataGrid;
import io.jmix.flowui.view.DialogMode;
import io.jmix.flowui.view.LookupComponent;
import io.jmix.flowui.view.StandardListView;
import io.jmix.flowui.view.Subscribe;
import io.jmix.flowui.view.Supply;
import io.jmix.flowui.view.Target;
import io.jmix.flowui.view.ViewComponent;
import io.jmix.flowui.view.ViewController;
import io.jmix.flowui.view.ViewDescriptor;
import uz.kapitalbank.allocation.entity.AllocObject;
import uz.kapitalbank.allocation.entity.FillMode;
import uz.kapitalbank.allocation.entity.User;
import uz.kapitalbank.allocation.view.main.MainView;

import java.util.Map;
import java.util.UUID;

@Route(value = "alloc/objects", layout = MainView.class)
@ViewController(id = "AllocObject.list")
@ViewDescriptor(path = "allocObject-list-view.xml")
@LookupComponent("allocObjectsDataGrid")
@DialogMode(width = "64em")
public class AllocObjectListView extends StandardListView<AllocObject> {

    @ViewComponent
    private DataGrid<AllocObject> allocObjectsDataGrid;
    @ViewComponent("allocObjectsDataGrid.removeAction")
    private RemoveAction<AllocObject> removeAction;

    @ViewComponent
    private CollectionLoader<AllocObject> allocObjectsDl;
    @ViewComponent
    private EntityComboBox<ObjectGroup> groupFilterField;
    @ViewComponent
    private JmixCheckbox activeOnlyField;
    @ViewComponent
    private JmixCheckbox mineOnlyField;

    @Autowired
    private ObjectGroupHierarchy objectGroupHierarchy;
    @Autowired
    private CurrentAuthentication currentAuthentication;
    @Autowired
    private TimeSource timeSource;
    @Autowired
    private MetadataTools metadataTools;

    private Map<UUID, String> groupKindNames = Map.of();

    @Subscribe
    public void onInit(final InitEvent event) {
        removeAction.addEnabledRule(() -> allocObjectsDataGrid.getSelectedItems().stream()
                .noneMatch(object -> object.getObjectGroup().getFillMode() == FillMode.AUTO));
        activeOnlyField.setValue(true);
        applyQuickFilters();
        groupFilterField.addValueChangeListener(change -> reload());
        activeOnlyField.addValueChangeListener(change -> reload());
        mineOnlyField.addValueChangeListener(change -> reload());
    }

    @Subscribe(id = "allocObjectsDc", target = Target.DATA_CONTAINER)
    public void onAllocObjectsDcCollectionChange(final CollectionContainer.CollectionChangeEvent<AllocObject> event) {
        groupKindNames = objectGroupHierarchy.kindNames();
    }

    @Supply(to = "allocObjectsDataGrid.kind", subject = "renderer")
    private Renderer<AllocObject> kindRenderer() {
        return new TextRenderer<>(object -> object.getObjectKind() != null ? object.getObjectKind().getName()
                : groupKindNames.getOrDefault(object.getObjectGroup().getId(), ""));
    }

    @Supply(to = "allocObjectsDataGrid.businessOwner", subject = "renderer")
    private Renderer<AllocObject> businessOwnerRenderer() {
        return new TextRenderer<>(object -> {
            User owner = object.getBusinessOwner() != null ? object.getBusinessOwner()
                    : object.getObjectGroup().getBusinessOwner();
            return owner == null ? "" : metadataTools.getInstanceName(owner);
        });
    }

    private void reload() {
        applyQuickFilters();
        allocObjectsDl.load();
    }

    private void applyQuickFilters() {
        setOrRemove("groupIds", groupFilterField.getValue() == null ? null
                : objectGroupHierarchy.withDescendants(groupFilterField.getValue().getId()));
        setOrRemove("activeOn", activeOnlyField.getValue() ? timeSource.now().toLocalDate() : null);
        setOrRemove("businessOwner", mineOnlyField.getValue() ? currentAuthentication.getUser().getUsername() : null);
    }

    private void setOrRemove(String parameter, @Nullable Object value) {
        if (value == null) {
            allocObjectsDl.removeParameter(parameter);
        } else {
            allocObjectsDl.setParameter(parameter, value);
        }
    }
}
