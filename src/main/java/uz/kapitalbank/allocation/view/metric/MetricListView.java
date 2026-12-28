package uz.kapitalbank.allocation.view.metric;

import com.vaadin.flow.router.Route;
import io.jmix.core.DataManager;
import io.jmix.flowui.action.list.RemoveAction;
import io.jmix.flowui.component.grid.DataGrid;
import io.jmix.flowui.component.grid.TreeDataGrid;
import io.jmix.flowui.model.CollectionContainer;
import io.jmix.flowui.model.CollectionLoader;
import uz.kapitalbank.allocation.entity.MetricGroup;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import io.jmix.flowui.view.DialogMode;
import io.jmix.flowui.view.LookupComponent;
import io.jmix.flowui.view.StandardListView;
import io.jmix.flowui.view.Subscribe;
import io.jmix.flowui.view.ViewComponent;
import io.jmix.flowui.view.ViewController;
import io.jmix.flowui.view.ViewDescriptor;
import org.springframework.beans.factory.annotation.Autowired;
import uz.kapitalbank.allocation.entity.Metric;
import uz.kapitalbank.allocation.metric.MetricDependencies;
import uz.kapitalbank.allocation.view.main.MainView;

@Route(value = "alloc/metrics", layout = MainView.class)
@ViewController(id = "Metric.list")
@ViewDescriptor(path = "metric-list-view.xml")
@LookupComponent("metricsDataGrid")
@DialogMode(width = "64em")
public class MetricListView extends StandardListView<Metric> {

    @ViewComponent
    private DataGrid<Metric> metricsDataGrid;
    @ViewComponent("metricsDataGrid.removeAction")
    private RemoveAction<Metric> removeAction;

    @Autowired
    private MetricDependencies metricDependencies;
    @Autowired
    private DataManager dataManager;

    @ViewComponent
    private TreeDataGrid<MetricGroup> metricGroupsDataGrid;
    @ViewComponent
    private CollectionContainer<MetricGroup> metricGroupsDc;
    @ViewComponent
    private CollectionLoader<Metric> metricsDl;

    @Subscribe
    public void onInit(final InitEvent event) {
        removeAction.addEnabledRule(() -> metricsDataGrid.getSelectedItems().stream().noneMatch(this::isUsed));
        metricGroupsDataGrid.addSelectionListener(selection -> showMetricsOfSelectedGroup());
    }

    @Subscribe
    public void onReady(final ReadyEvent event) {
        metricGroupsDataGrid.expandRecursively(
                metricGroupsDc.getItems().stream().filter(group -> group.getParent() == null), 3);
    }

    private void showMetricsOfSelectedGroup() {
        MetricGroup selected = metricGroupsDataGrid.getSingleSelectedItem();
        if (selected == null) {
            metricsDl.removeParameter("groupIds");
        } else {
            metricsDl.setParameter("groupIds", withNestedGroups(selected));
        }
        metricsDl.load();
    }

    private Set<UUID> withNestedGroups(MetricGroup root) {
        Set<UUID> ids = new HashSet<>(Set.of(root.getId()));
        boolean grown = true;
        while (grown) {
            grown = metricGroupsDc.getItems().stream()
                    .filter(group -> group.getParent() != null && ids.contains(group.getParent().getId()))
                    .map(group -> ids.add(group.getId()))
                    .reduce(false, Boolean::logicalOr);
        }
        return ids;
    }

    private boolean isUsed(Metric metric) {
        return !metricDependencies.dependentCodes(metric.getMetricCode()).isEmpty()
                || count("select count(e) from ObjectLink e where e.weightMetric = :metric", metric) > 0
                || count("select count(e) from MetricValue e where e.metric = :metric", metric) > 0;
    }

    private long count(String query, Metric metric) {
        return dataManager.loadValue(query, Long.class).parameter("metric", metric).one();
    }
}
