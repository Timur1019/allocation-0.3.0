package uz.kapitalbank.allocation.view.objectkind;

import com.vaadin.flow.router.Route;
import io.jmix.flowui.view.EditedEntityContainer;
import io.jmix.flowui.view.StandardDetailView;
import io.jmix.flowui.view.ViewController;
import io.jmix.flowui.view.ViewDescriptor;
import uz.kapitalbank.allocation.entity.ObjectKind;
import uz.kapitalbank.allocation.view.main.MainView;

@Route(value = "alloc/object-kinds/:id", layout = MainView.class)
@ViewController(id = "ObjectKind.detail")
@ViewDescriptor(path = "objectKind-detail-view.xml")
@EditedEntityContainer("objectKindDc")
public class ObjectKindDetailView extends StandardDetailView<ObjectKind> {
}
