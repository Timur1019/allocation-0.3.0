package uz.kapitalbank.allocation.view.metrickind;

import com.vaadin.flow.router.Route;
import io.jmix.flowui.view.DialogMode;
import io.jmix.flowui.view.LookupComponent;
import io.jmix.flowui.view.StandardListView;
import io.jmix.flowui.view.ViewController;
import io.jmix.flowui.view.ViewDescriptor;
import uz.kapitalbank.allocation.entity.MetricKind;
import uz.kapitalbank.allocation.view.main.MainView;

@Route(value = "alloc/metric-kinds", layout = MainView.class)
@ViewController(id = "MetricKind.list")
@ViewDescriptor(path = "metricKind-list-view.xml")
@LookupComponent("metricKindsDataGrid")
@DialogMode(width = "64em")
public class MetricKindListView extends StandardListView<MetricKind> {
}
