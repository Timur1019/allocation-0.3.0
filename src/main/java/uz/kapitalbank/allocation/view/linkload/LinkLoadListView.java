package uz.kapitalbank.allocation.view.linkload;

import com.vaadin.flow.router.Route;
import io.jmix.core.security.CurrentAuthentication;
import io.jmix.core.security.EntityOp;
import io.jmix.flowui.Notifications;
import io.jmix.flowui.action.list.ItemTrackingAction;
import io.jmix.flowui.component.grid.DataGrid;
import io.jmix.flowui.kit.action.ActionPerformedEvent;
import io.jmix.flowui.view.DialogMode;
import io.jmix.flowui.view.LookupComponent;
import io.jmix.flowui.view.MessageBundle;
import io.jmix.flowui.view.StandardListView;
import io.jmix.flowui.view.Subscribe;
import io.jmix.flowui.view.ViewComponent;
import io.jmix.flowui.view.ViewController;
import io.jmix.flowui.view.ViewDescriptor;
import org.springframework.beans.factory.annotation.Autowired;
import uz.kapitalbank.allocation.entity.CalcRun;
import uz.kapitalbank.allocation.entity.LinkLoad;
import uz.kapitalbank.allocation.entity.TriggerType;
import uz.kapitalbank.allocation.run.CalcRunQueue;
import uz.kapitalbank.allocation.view.main.MainView;

@Route(value = "alloc/link-loads", layout = MainView.class)
@ViewController(id = "LinkLoad.list")
@ViewDescriptor(path = "linkLoad-list-view.xml")
@LookupComponent("linkLoadsDataGrid")
@DialogMode(width = "64em")
public class LinkLoadListView extends StandardListView<LinkLoad> {

    @ViewComponent
    private DataGrid<LinkLoad> linkLoadsDataGrid;
    @ViewComponent("linkLoadsDataGrid.fillLinksAction")
    private ItemTrackingAction<LinkLoad> fillLinksAction;
    @ViewComponent
    private MessageBundle messageBundle;

    @Autowired
    private CalcRunQueue calcRunQueue;
    @Autowired
    private CurrentAuthentication currentAuthentication;
    @Autowired
    private Notifications notifications;

    @Subscribe
    public void onInit(final InitEvent event) {
        fillLinksAction.setConstraintEntityOp(EntityOp.UPDATE);
    }

    @Subscribe("linkLoadsDataGrid.fillLinksAction")
    public void onFillLinksAction(final ActionPerformedEvent event) {
        LinkLoad linkLoad = linkLoadsDataGrid.getSingleSelectedItem();
        if (linkLoad == null) {
            return;
        }
        CalcRun run = calcRunQueue.enqueueLinkLoad(linkLoad, TriggerType.MANUAL,
                currentAuthentication.getUser().getUsername());
        notifications.create(messageBundle.formatMessage("fillQueued", run.getSysCode()))
                .withType(Notifications.Type.SUCCESS)
                .show();
    }
}
