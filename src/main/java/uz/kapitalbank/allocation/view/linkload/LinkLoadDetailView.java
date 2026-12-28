package uz.kapitalbank.allocation.view.linkload;

import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import uz.kapitalbank.allocation.entity.QueryOwnerType;
import uz.kapitalbank.allocation.view.QueryPanels;
import com.vaadin.flow.component.AbstractField;
import com.vaadin.flow.component.ClickEvent;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.router.Route;
import io.jmix.core.EntityStates;
import io.jmix.core.security.CurrentAuthentication;
import io.jmix.flowui.Dialogs;
import io.jmix.flowui.Notifications;
import io.jmix.flowui.component.combobox.EntityComboBox;
import io.jmix.flowui.component.combobox.JmixComboBox;
import io.jmix.flowui.component.textfield.JmixBigDecimalField;
import io.jmix.flowui.model.InstanceContainer;
import io.jmix.flowui.view.EditedEntityContainer;
import io.jmix.flowui.view.MessageBundle;
import io.jmix.flowui.view.StandardDetailView;
import io.jmix.flowui.view.Subscribe;
import io.jmix.flowui.view.Target;
import io.jmix.flowui.view.ViewComponent;
import io.jmix.flowui.view.ViewController;
import io.jmix.flowui.view.ViewDescriptor;
import org.quartz.CronExpression;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.util.StringUtils;
import uz.kapitalbank.allocation.entity.LinkLoad;
import uz.kapitalbank.allocation.entity.Metric;
import uz.kapitalbank.allocation.entity.WeightMode;
import uz.kapitalbank.allocation.integration.SqlQueryException;
import uz.kapitalbank.allocation.run.CalcRunQueue;
import uz.kapitalbank.allocation.run.TestOutcome;
import uz.kapitalbank.allocation.security.EntityPermissions;
import uz.kapitalbank.allocation.service.LinkLoadResult;
import uz.kapitalbank.allocation.service.LinkLoader;
import uz.kapitalbank.allocation.view.FormChecks;
import uz.kapitalbank.allocation.view.main.MainView;

import java.util.LinkedHashMap;
import java.util.Map;

@Route(value = "alloc/link-loads/:id", layout = MainView.class)
@ViewController(id = "LinkLoad.detail")
@ViewDescriptor(path = "linkLoad-detail-view.xml")
@EditedEntityContainer("linkLoadDc")
public class LinkLoadDetailView extends StandardDetailView<LinkLoad> {

    private static final Map<String, String> SCHEDULE_PRESETS = schedulePresets();

    @ViewComponent
    private MessageBundle messageBundle;
    @ViewComponent
    private JmixComboBox<String> schedulePresetField;
    @ViewComponent
    private JmixBigDecimalField weightPctField;
    @ViewComponent
    private JmixBigDecimalField weightAmountField;
    @ViewComponent
    private EntityComboBox<Metric> weightMetricField;
    @ViewComponent
    private Button checkQueryButton;

    @Autowired
    private LinkLoader linkLoader;
    @Autowired
    private CalcRunQueue calcRunQueue;
    @Autowired
    private CurrentAuthentication currentAuthentication;
    @Autowired
    private EntityPermissions entityPermissions;
    @Autowired
    private EntityStates entityStates;
    @Autowired
    private Dialogs dialogs;
    @Autowired
    private Notifications notifications;
    @Autowired
    private QueryPanels queryPanels;
    @ViewComponent
    private VerticalLayout historyBox;

    @Subscribe
    public void onReady(final ReadyEvent event) {
        schedulePresetField.setItems(SCHEDULE_PRESETS.keySet());
        schedulePresetField.setItemLabelGenerator(cron -> messageBundle.getMessage(SCHEDULE_PRESETS.get(cron)));
        checkQueryButton.setEnabled(entityPermissions.canUpdate(LinkLoad.class));
        refreshWeightFields();
        if (!entityStates.isNew(getEditedEntity())) {
            historyBox.add(queryPanels.history(QueryOwnerType.LINK_LOAD, getEditedEntity().getId()));
        }
    }

    @Subscribe(id = "showDetailButton", subject = "clickListener")
    public void onShowDetailButtonClick(final ClickEvent<Button> event) {
        queryPanels.showDetail(getEditedEntity().getDetailSql(), Map.of());
    }

    @Subscribe("schedulePresetField")
    public void onSchedulePresetChange(
            final AbstractField.ComponentValueChangeEvent<JmixComboBox<String>, String> event) {
        if (event.isFromClient() && event.getValue() != null) {
            getEditedEntity().setScheduleCron(event.getValue());
        }
    }

    @Subscribe(id = "linkLoadDc", target = Target.DATA_CONTAINER)
    public void onLinkLoadDcItemPropertyChange(final InstanceContainer.ItemPropertyChangeEvent<LinkLoad> event) {
        if ("weightMode".equals(event.getProperty())) {
            refreshWeightFields();
        }
    }

    private void refreshWeightFields() {
        WeightMode mode = getEditedEntity().getWeightMode();
        weightPctField.setVisible(mode == WeightMode.FIXED_PCT);
        weightAmountField.setVisible(mode == WeightMode.FIXED_SUM);
        weightMetricField.setVisible(mode != null && mode.usesMetric());
    }

    @Subscribe(id = "checkQueryButton", subject = "clickListener")
    public void onCheckQueryButtonClick(final ClickEvent<Button> event) {
        LinkLoad linkLoad = getEditedEntity();
        if (!entityPermissions.canUpdate(LinkLoad.class)) {
            return;
        }
        if (linkLoad.getFromGroup() == null || linkLoad.getToGroup() == null
                || !StringUtils.hasText(linkLoad.getLoadSql())) {
            notifications.show(messageBundle.getMessage("groupsAndSqlRequired"));
            return;
        }
        try {
            LinkLoadResult result = linkLoader.preview(linkLoad);
            recordTest(TestOutcome.success(result.rowsTotal(), result.errors(), result.executedSql()));
            LinkLoadResultDialog.show(dialogs, messageBundle, messageBundle.getMessage("checkQuery"), result);
        } catch (SqlQueryException e) {
            recordTest(TestOutcome.failure(linkLoad.getLoadSql(), e.getMessage()));
            notifications.create(e.getMessage()).withType(Notifications.Type.ERROR).show();
        }
    }

    private void recordTest(TestOutcome outcome) {
        if (!entityStates.isNew(getEditedEntity())) {
            calcRunQueue.recordLinkLoadTest(getEditedEntity(), currentAuthentication.getUser().getUsername(), outcome);
        }
    }

    @Subscribe
    public void onValidation(final ValidationEvent event) {
        LinkLoad linkLoad = getEditedEntity();
        WeightMode mode = linkLoad.getWeightMode();
        if (mode == WeightMode.FIXED_PCT && FormChecks.notPercent(linkLoad.getWeightPct())) {
            event.getErrors().add(messageBundle.getMessage("weightPctRequired"));
        }
        if (mode != null && mode.usesMetric() && linkLoad.getWeightMetric() == null) {
            event.getErrors().add(messageBundle.getMessage("weightMetricRequired"));
        }
        if (mode == WeightMode.FIXED_SUM
                && (linkLoad.getWeightAmount() == null || linkLoad.getWeightAmount().signum() == 0)) {
            event.getErrors().add(messageBundle.getMessage("weightAmountRequired"));
        }
        if (StringUtils.hasText(linkLoad.getScheduleCron())
                && !CronExpression.isValidExpression(linkLoad.getScheduleCron())) {
            event.getErrors().add(messageBundle.getMessage("scheduleInvalid"));
        }
    }

    @Subscribe
    public void onBeforeSave(final BeforeSaveEvent event) {
        LinkLoad linkLoad = getEditedEntity();
        WeightMode mode = linkLoad.getWeightMode();
        if (mode != WeightMode.FIXED_PCT) {
            linkLoad.setWeightPct(null);
        }
        if (mode != WeightMode.FIXED_SUM) {
            linkLoad.setWeightAmount(null);
        }
        if (mode == null || !mode.usesMetric()) {
            linkLoad.setWeightMetric(null);
        }
    }

    private static Map<String, String> schedulePresets() {
        Map<String, String> presets = new LinkedHashMap<>();
        presets.put("0 30 6 * * ?", "scheduleDaily");
        presets.put("0 30 6 ? * MON", "scheduleWeekly");
        presets.put("0 30 7 1 * ?", "scheduleMonthly");
        return presets;
    }
}
