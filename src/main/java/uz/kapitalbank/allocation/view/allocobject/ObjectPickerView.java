package uz.kapitalbank.allocation.view.allocobject;

import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.data.value.ValueChangeMode;
import com.vaadin.flow.router.Route;
import io.jmix.core.TimeSource;
import io.jmix.flowui.component.grid.DataGrid;
import io.jmix.flowui.component.grid.TreeDataGrid;
import io.jmix.flowui.component.textfield.TypedTextField;
import io.jmix.flowui.model.CollectionLoader;
import io.jmix.flowui.view.DialogMode;
import io.jmix.flowui.view.LookupComponent;
import io.jmix.flowui.view.StandardListView;
import io.jmix.flowui.view.Subscribe;
import io.jmix.flowui.view.ViewComponent;
import io.jmix.flowui.view.ViewController;
import io.jmix.flowui.view.ViewDescriptor;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.util.StringUtils;
import uz.kapitalbank.allocation.entity.AllocObject;
import uz.kapitalbank.allocation.entity.ObjectGroup;
import uz.kapitalbank.allocation.service.ObjectGroupHierarchy;
import uz.kapitalbank.allocation.view.main.MainView;

import java.util.Locale;
import java.util.UUID;

/**
 * Lookup of active objects by the tree of their groups.
 */
@Route(value = "alloc/object-picker", layout = MainView.class)
@ViewController(id = "AllocObject.picker")
@ViewDescriptor(path = "object-picker-view.xml")
@LookupComponent("objectsDataGrid")
@DialogMode(width = "70em", height = "44em")
public class ObjectPickerView extends StandardListView<AllocObject> {

    @ViewComponent
    private TreeDataGrid<ObjectGroup> groupsDataGrid;
    @ViewComponent
    private DataGrid<AllocObject> objectsDataGrid;
    @ViewComponent
    private CollectionLoader<ObjectGroup> groupsDl;
    @ViewComponent
    private CollectionLoader<AllocObject> objectsDl;
    @ViewComponent
    private TypedTextField<String> searchField;

    @Autowired
    private ObjectGroupHierarchy objectGroupHierarchy;
    @Autowired
    private TimeSource timeSource;

    @Nullable
    private UUID scopeGroupId;

    /**
     * Shows only the group and its nested groups.
     */
    public void limitToGroup(ObjectGroup group) {
        scopeGroupId = group.getId();
    }

    public void allowMultipleSelection() {
        objectsDataGrid.setSelectionMode(Grid.SelectionMode.MULTI);
    }

    @Subscribe
    public void onInit(final InitEvent event) {
        searchField.setValueChangeMode(ValueChangeMode.LAZY);
        searchField.addValueChangeListener(change -> reloadObjects());
        groupsDataGrid.addSelectionListener(selection -> reloadObjects());
    }

    @Subscribe
    public void onBeforeShow(final BeforeShowEvent event) {
        if (scopeGroupId != null) {
            groupsDl.setParameter("scopeIds", objectGroupHierarchy.withDescendants(scopeGroupId));
            objectsDl.setParameter("scopeIds", objectGroupHierarchy.withDescendants(scopeGroupId));
        }
        objectsDl.setParameter("activeOn", timeSource.now().toLocalDate());
        groupsDl.load();
        objectsDl.load();
        groupsDataGrid.expandRecursively(groupsDataGrid.getItems().getItems().stream()
                .filter(group -> group.getParent() == null || group.getId().equals(scopeGroupId)), 1);
    }

    private void reloadObjects() {
        ObjectGroup selected = groupsDataGrid.getSingleSelectedItem();
        if (selected == null) {
            objectsDl.removeParameter("groupIds");
        } else {
            objectsDl.setParameter("groupIds", objectGroupHierarchy.withDescendants(selected.getId()));
        }
        if (StringUtils.hasText(searchField.getValue())) {
            objectsDl.setParameter("search", "%" + searchField.getValue().trim().toLowerCase(Locale.ROOT) + "%");
        } else {
            objectsDl.removeParameter("search");
        }
        objectsDl.load();
    }
}
