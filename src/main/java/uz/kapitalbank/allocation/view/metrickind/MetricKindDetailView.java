package uz.kapitalbank.allocation.view.metrickind;

import com.vaadin.flow.router.Route;
import io.jmix.flowui.view.EditedEntityContainer;
import io.jmix.flowui.view.StandardDetailView;
import io.jmix.flowui.view.ViewController;
import io.jmix.flowui.view.ViewDescriptor;
import uz.kapitalbank.allocation.entity.MetricKind;
import uz.kapitalbank.allocation.view.main.MainView;

@Route(value = "alloc/metric-kinds/:id", layout = MainView.class)
@ViewController(id = "MetricKind.detail")
@ViewDescriptor(path = "metricKind-detail-view.xml")
@EditedEntityContainer("metricKindDc")
public class MetricKindDetailView extends StandardDetailView<MetricKind> {
}
