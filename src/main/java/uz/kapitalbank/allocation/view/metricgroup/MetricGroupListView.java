package uz.kapitalbank.allocation.view.metricgroup;

import com.vaadin.flow.router.Route;
import io.jmix.core.LoadContext;
import io.jmix.flowui.view.DialogMode;
import io.jmix.flowui.component.grid.TreeDataGrid;
import io.jmix.flowui.model.CollectionChangeType;
import io.jmix.flowui.model.CollectionContainer;
import io.jmix.flowui.view.Install;
import io.jmix.flowui.view.Subscribe;
import io.jmix.flowui.view.ViewComponent;
import io.jmix.flowui.view.Target;
import org.springframework.beans.factory.annotation.Autowired;
import uz.kapitalbank.allocation.view.TreeBranchLoader;

import java.util.Comparator;
import java.util.List;
import io.jmix.flowui.view.LookupComponent;
import io.jmix.flowui.view.StandardListView;
import io.jmix.flowui.view.ViewController;
import io.jmix.flowui.view.ViewDescriptor;
import uz.kapitalbank.allocation.entity.MetricGroup;
import uz.kapitalbank.allocation.view.main.MainView;

@Route(value = "alloc/metric-groups", layout = MainView.class)
@ViewController(id = "MetricGroup.list")
@ViewDescriptor(path = "metricGroup-list-view.xml")
@LookupComponent("metricGroupsDataGrid")
@DialogMode(width = "64em")
public class MetricGroupListView extends StandardListView<MetricGroup> {

    @ViewComponent
    private TreeDataGrid<MetricGroup> metricGroupsDataGrid;
    @Autowired
    private TreeBranchLoader treeBranchLoader;

    private boolean expandOnLoad;

    @Install(to = "metricGroupsDl", target = Target.DATA_LOADER)
    private List<MetricGroup> loadGroupsWithAncestors(final LoadContext<MetricGroup> context) {
        List<MetricGroup> groups = treeBranchLoader.load(context, MetricGroup::getParent,
                Comparator.comparing(MetricGroup::getSortOrder));
        expandOnLoad = treeBranchLoader.isPartOfTree(context, groups);
        return groups;
    }

    @Subscribe(id = "metricGroupsDc", target = Target.DATA_CONTAINER)
    public void onMetricGroupsDcCollectionChange(final CollectionContainer.CollectionChangeEvent<MetricGroup> event) {
        if (expandOnLoad && event.getChangeType() == CollectionChangeType.REFRESH) {
            metricGroupsDataGrid.expandRecursively(
                    event.getSource().getItems().stream().filter(group -> group.getParent() == null).toList(), 10);
        }
    }
}
