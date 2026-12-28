package uz.kapitalbank.allocation.view.objectkind;

import com.vaadin.flow.router.Route;
import io.jmix.flowui.view.DialogMode;
import io.jmix.flowui.view.LookupComponent;
import io.jmix.flowui.view.StandardListView;
import io.jmix.flowui.view.ViewController;
import io.jmix.flowui.view.ViewDescriptor;
import uz.kapitalbank.allocation.entity.ObjectKind;
import uz.kapitalbank.allocation.view.main.MainView;

@Route(value = "alloc/object-kinds", layout = MainView.class)
@ViewController(id = "ObjectKind.list")
@ViewDescriptor(path = "objectKind-list-view.xml")
@LookupComponent("objectKindsDataGrid")
@DialogMode(width = "64em")
public class ObjectKindListView extends StandardListView<ObjectKind> {
}
