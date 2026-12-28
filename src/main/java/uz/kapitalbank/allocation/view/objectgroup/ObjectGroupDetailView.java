package uz.kapitalbank.allocation.view.objectgroup;

import uz.kapitalbank.allocation.service.DonorCounter;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.data.renderer.Renderer;
import com.vaadin.flow.data.renderer.TextRenderer;
import io.jmix.core.TimeSource;
import io.jmix.flowui.DialogWindows;
import io.jmix.flowui.component.checkbox.JmixCheckbox;
import io.jmix.flowui.component.grid.DataGrid;
import io.jmix.flowui.component.tabsheet.JmixTabSheet;
import io.jmix.flowui.model.CollectionContainer;
import io.jmix.flowui.view.Supply;
import uz.kapitalbank.allocation.entity.Metric;
import uz.kapitalbank.allocation.entity.MetricGrain;
import uz.kapitalbank.allocation.entity.ObjectLink;
import uz.kapitalbank.allocation.service.ObjectGroupHierarchy;
import uz.kapitalbank.allocation.view.CardPanels;
import java.util.UUID;
import java.util.stream.Stream;
import io.jmix.core.FetchPlan;
import uz.kapitalbank.allocation.entity.AllocObject;
import uz.kapitalbank.allocation.entity.QueryOwnerType;
import uz.kapitalbank.allocation.view.QueryPanels;
import org.jspecify.annotations.Nullable;
import java.math.BigDecimal;
import java.time.LocalDate;
import com.vaadin.flow.component.AbstractField;
import com.vaadin.flow.component.ClickEvent;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import io.jmix.flowui.component.codeeditor.CodeEditor;
import io.jmix.flowui.component.textfield.TypedTextField;
import io.jmix.flowui.model.InstanceContainer;
import io.jmix.flowui.view.Target;
import java.util.LinkedHashMap;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.router.Route;
import io.jmix.core.DataManager;
import io.jmix.core.EntityStates;
import io.jmix.flowui.Dialogs;
import io.jmix.flowui.Notifications;
import io.jmix.flowui.component.combobox.JmixComboBox;
import io.jmix.flowui.view.EditedEntityContainer;
import io.jmix.flowui.view.MessageBundle;
import io.jmix.flowui.view.StandardDetailView;
import io.jmix.flowui.view.Subscribe;
import io.jmix.flowui.view.ViewComponent;
import io.jmix.flowui.view.ViewController;
import io.jmix.flowui.view.ViewDescriptor;
import uz.kapitalbank.allocation.run.CalcRunQueue;
import uz.kapitalbank.allocation.run.TestOutcome;
import uz.kapitalbank.allocation.security.EntityPermissions;
import uz.kapitalbank.allocation.service.ObjectLoadResult;
import io.jmix.core.security.CurrentAuthentication;
import org.quartz.CronExpression;
import io.jmix.flowui.component.datepicker.TypedDatePicker;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.util.StringUtils;
import uz.kapitalbank.allocation.entity.FillMode;
import uz.kapitalbank.allocation.entity.ObjectGroup;
import uz.kapitalbank.allocation.integration.CodeName;
import uz.kapitalbank.allocation.integration.OrgStructureProvider;
import uz.kapitalbank.allocation.integration.SqlQueryException;
import uz.kapitalbank.allocation.integration.UmidaDictionaries;
import uz.kapitalbank.allocation.service.ObjectGroupLoader;
import uz.kapitalbank.allocation.view.FormChecks;
import uz.kapitalbank.allocation.view.main.MainView;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Route(value = "alloc/object-groups/:id", layout = MainView.class)
@ViewController(id = "ObjectGroup.detail")
@ViewDescriptor(path = "objectGroup-detail-view.xml")
@EditedEntityContainer("objectGroupDc")
public class ObjectGroupDetailView extends StandardDetailView<ObjectGroup> {

    @ViewComponent
    private MessageBundle messageBundle;
    @ViewComponent
    private JmixComboBox<String> domainCodeField;
    @ViewComponent
    private JmixComboBox<String> dataProductCodeField;
    @ViewComponent
    private JmixComboBox<String> ownerDeptCodeField;
    @ViewComponent
    private JmixComboBox<String> schedulePresetField;
    @ViewComponent
    private TypedTextField<String> scheduleCronField;

    @Autowired
    private UmidaDictionaries umidaDictionaries;
    @Autowired
    private OrgStructureProvider orgStructureProvider;
    @Autowired
    private ObjectGroupLoader objectGroupLoader;
    @Autowired
    private DataManager dataManager;
    @Autowired
    private EntityStates entityStates;
    @Autowired
    private Dialogs dialogs;
    @Autowired
    private Notifications notifications;

    @Autowired
    private CalcRunQueue calcRunQueue;
    @Autowired
    private CurrentAuthentication currentAuthentication;

    private static final Map<String, String> SCHEDULE_PRESETS = schedulePresets();

    @ViewComponent
    private Button checkQueryButton;
    @Autowired
    private EntityPermissions entityPermissions;

    private FillMode loadedFillMode;
    private Map<UUID, String> groupKindNames = Map.of();
    private DonorCounter.Counts donorCounts = new DonorCounter.Counts(Map.of(), Map.of());
    private Map<UUID, BigDecimal> periodValues = Map.of();

    @ViewComponent
    private CollectionContainer<Metric> metricsDc;
    @ViewComponent
    private VerticalLayout historyBox;
    @ViewComponent
    private VerticalLayout queriesBox;
    @Autowired
    private QueryPanels queryPanels;

    @ViewComponent
    private CollectionContainer<ObjectLink> objectLinksDc;
    @ViewComponent
    private CollectionContainer<ObjectLink> relatedLinksDc;
    @ViewComponent
    private DataGrid<ObjectLink> objectLinksDataGrid;
    @ViewComponent
    private JmixCheckbox relatedActiveOnlyField;
    @ViewComponent
    private Span donorTotals;
    @Autowired
    private DonorCounter donorCounter;
    @ViewComponent
    private TypedDatePicker<LocalDate> metricsPeriodField;
    @ViewComponent
    private VerticalLayout economicsBox;
    @ViewComponent
    private VerticalLayout relatedBox;
    @ViewComponent
    private VerticalLayout metricsBox;
    @ViewComponent
    private VerticalLayout linksBox;
    @ViewComponent
    private JmixTabSheet tabSheet;
    @ViewComponent
    private Button createLinkButton;
    @ViewComponent
    private Button editLinkButton;
    @ViewComponent
    private Button createMetricButton;

    @Autowired
    private CardPanels cardPanels;
    @Autowired
    private ObjectGroupHierarchy objectGroupHierarchy;
    @Autowired
    private DialogWindows dialogWindows;
    @Autowired
    private TimeSource timeSource;

    @Subscribe
    public void onInit(final InitEvent event) {
        bindCodeNames(domainCodeField, umidaDictionaries.domains());
        bindCodeNames(dataProductCodeField, umidaDictionaries.dataProducts());
        bindCodeNames(ownerDeptCodeField, orgStructureProvider.departments());
    }

    @Subscribe
    public void onReady(final ReadyEvent event) {
        loadedFillMode = entityStates.isNew(getEditedEntity()) ? null : getEditedEntity().getFillMode();
        schedulePresetField.setItems(SCHEDULE_PRESETS.keySet());
        schedulePresetField.setItemLabelGenerator(cron -> messageBundle.getMessage(SCHEDULE_PRESETS.get(cron)));
        checkQueryButton.setEnabled(entityPermissions.canUpdate(ObjectGroup.class));
        refreshAutoFields();
        groupKindNames = objectGroupHierarchy.kindNames();
        initCardTabs();
        if (!entityStates.isNew(getEditedEntity())) {
            economicsBox.add(cardPanels.groupDashboard(getEditedEntity().getGroupCode()));
            historyBox.add(queryPanels.history(QueryOwnerType.OBJECT_GROUP, getEditedEntity().getId()));
        }
    }

    @Subscribe(id = "showDetailButton", subject = "clickListener")
    public void onShowDetailButtonClick(final ClickEvent<Button> event) {
        queryPanels.showDetail(getEditedEntity().getDetailSql(), Map.of());
    }

    @Supply(to = "metricsDataGrid.periodValue", subject = "renderer")
    private Renderer<Metric> periodValueRenderer() {
        return new TextRenderer<>(metric -> {
            BigDecimal value = periodValues.get(metric.getId());
            return value == null ? "" : value.stripTrailingZeros().toPlainString();
        });
    }

    private void initCardTabs() {
        boolean stored = !entityStates.isNew(getEditedEntity());
        Stream.of(relatedBox, metricsBox, economicsBox, linksBox)
                .forEach(content -> tabSheet.getTab(content).setVisible(stored));
        if (!stored) {
            return;
        }
        tabSheet.addSelectedChangeListener(change -> tabSheet.getContentByTab(change.getSelectedTab())
                .getChildren()
                .filter(Grid.class::isInstance)
                .forEach(grid -> ((Grid<?>) grid).recalculateColumnWidths()));
        relatedActiveOnlyField.setValue(true);
        relatedActiveOnlyField.addValueChangeListener(change -> loadRelatedLinks());
        metricsPeriodField.setValue(timeSource.now().toLocalDate().minusMonths(1).withDayOfMonth(1));
        metricsPeriodField.addValueChangeListener(change -> loadMetrics());
        createLinkButton.setEnabled(entityPermissions.canCreate(ObjectLink.class));
        editLinkButton.setEnabled(entityPermissions.canUpdate(ObjectLink.class));
        createMetricButton.setEnabled(entityPermissions.canCreate(Metric.class));
        loadRelatedLinks();
        loadLinks();
        loadMetrics();
    }

    @Supply(to = "relatedDataGrid.donor", subject = "renderer")
    private Renderer<ObjectLink> donorRenderer() {
        return new TextRenderer<>(link -> link.getFromObject() != null ? link.getFromObject().getObjectName()
                : link.getFromGroup().getGroupName());
    }

    @Supply(to = "relatedDataGrid.donorCount", subject = "renderer")
    private Renderer<ObjectLink> donorCountRenderer() {
        return new TextRenderer<>(link -> String.valueOf(donorCounts.byLink().getOrDefault(link.getId(), 0)));
    }

    @Supply(to = "relatedDataGrid.donorKind", subject = "renderer")
    private Renderer<ObjectLink> donorKindRenderer() {
        return new TextRenderer<>(link -> {
            AllocObject donor = link.getFromObject();
            if (donor != null && donor.getObjectKind() != null) {
                return donor.getObjectKind().getName();
            }
            UUID groupId = donor != null ? donor.getObjectGroup().getId() : link.getFromGroup().getId();
            return groupKindNames.getOrDefault(groupId, "");
        });
    }

    @Subscribe(id = "createLinkButton", subject = "clickListener")
    public void onCreateLinkButtonClick(final ClickEvent<Button> event) {
        dialogWindows.detail(this, ObjectLink.class)
                .newEntity()
                .withInitializer(this::initNewLink)
                .withAfterCloseListener(close -> reloadLinks())
                .open();
    }

    @Subscribe(id = "editLinkButton", subject = "clickListener")
    public void onEditLinkButtonClick(final ClickEvent<Button> event) {
        ObjectLink selected = objectLinksDataGrid.getSingleSelectedItem();
        if (selected == null) {
            notifications.show(messageBundle.getMessage("selectLink"));
            return;
        }
        dialogWindows.detail(this, ObjectLink.class)
                .editEntity(selected)
                .withAfterCloseListener(close -> reloadLinks())
                .open();
    }

    @Subscribe(id = "createMetricButton", subject = "clickListener")
    public void onCreateMetricButtonClick(final ClickEvent<Button> event) {
        dialogWindows.detail(this, Metric.class)
                .newEntity()
                .withInitializer(metric -> {
                    metric.setGrain(MetricGrain.OBJECT);
                    metric.setObjectGroup(metricGroupOfCard());
                })
                .withAfterCloseListener(close -> loadMetrics())
                .open();
    }

    private void reloadLinks() {
        loadLinks();
        loadRelatedLinks();
    }

    @Nullable
    private LocalDate relatedActiveOn() {
        return relatedActiveOnlyField.getValue() ? timeSource.now().toLocalDate() : null;
    }

    private void initNewLink(ObjectLink link) {
        link.setToGroup(getEditedEntity());
    }

    private ObjectGroup metricGroupOfCard() {
        return getEditedEntity();
    }

    private void loadLinks() {
        objectLinksDc.setItems(cardPanels.linksOf(getEditedEntity()));
    }

    private void loadRelatedLinks() {
        List<ObjectLink> links = cardPanels.incomingLinks(null,
                objectGroupHierarchy.withAncestors(getEditedEntity().getId()), relatedActiveOn());
        donorCounts = donorCounter.count(links, timeSource.now().toLocalDate());
        relatedLinksDc.setItems(links);
        donorTotals.setText(donorCounts.byKind().isEmpty() ? "" : messageBundle.formatMessage("donorTotals",
                donorCounts.byKind().entrySet().stream()
                        .map(kind -> (kind.getKey().isEmpty() ? messageBundle.getMessage("noKind") : kind.getKey())
                                + " — " + kind.getValue())
                        .collect(Collectors.joining(", "))));
    }

    private void loadMetrics() {
        List<Metric> metrics = dataManager.load(Metric.class)
                .query("select e from Metric e where e.objectGroup = :group or e.linkedGroup = :group"
                        + " order by e.metricCode")
                .parameter("group", getEditedEntity())
                .fetchPlan(plan -> plan.addFetchPlan(FetchPlan.BASE).add("valueType", FetchPlan.INSTANCE_NAME))
                .list();
        LocalDate period = metricsPeriodField.getValue();
        periodValues = period == null || metrics.isEmpty() ? Map.of() : dataManager.loadValues(
                        "select e.metric.id, sum(e.val) from MetricValue e"
                                + " where e.metric in :metrics and e.periodStart = :period group by e.metric.id")
                .properties("metricId", "total")
                .parameter("metrics", metrics)
                .parameter("period", period.withDayOfMonth(1))
                .list()
                .stream()
                .filter(row -> row.getValue("total") != null)
                .collect(Collectors.toMap(row -> row.<UUID>getValue("metricId"), row -> row.<BigDecimal>getValue("total")));
        metricsDc.setItems(metrics);
    }

    @Subscribe("schedulePresetField")
    public void onSchedulePresetChange(
            final AbstractField.ComponentValueChangeEvent<JmixComboBox<String>, String> event) {
        if (event.isFromClient() && event.getValue() != null) {
            getEditedEntity().setScheduleCron(event.getValue());
        }
    }

    @Subscribe(id = "objectGroupDc", target = Target.DATA_CONTAINER)
    public void onObjectGroupDcItemPropertyChange(final InstanceContainer.ItemPropertyChangeEvent<ObjectGroup> event) {
        if ("fillMode".equals(event.getProperty())) {
            refreshAutoFields();
        }
    }

    private void refreshAutoFields() {
        boolean auto = getEditedEntity().getFillMode() == FillMode.AUTO;
        schedulePresetField.setVisible(auto);
        scheduleCronField.setVisible(auto);
        tabSheet.getTab(queriesBox).setVisible(auto);
    }

    @Subscribe(id = "checkQueryButton", subject = "clickListener")
    public void onCheckQueryButtonClick(final ClickEvent<Button> event) {
        ObjectGroup group = getEditedEntity();
        if (!entityPermissions.canUpdate(ObjectGroup.class)) {
            return;
        }
        if (group.getFillMode() != FillMode.AUTO || !StringUtils.hasText(group.getLoadSql())) {
            notifications.show(messageBundle.getMessage("autoSqlRequired"));
            return;
        }
        try {
            ObjectLoadResult result = objectGroupLoader.preview(group, group.getLoadSql());
            recordTest(TestOutcome.success(result.rowsTotal(), result.errors(), result.executedSql()));
            ObjectLoadResultDialog.show(dialogs, messageBundle, messageBundle.getMessage("checkQuery"), result);
        } catch (SqlQueryException e) {
            recordTest(TestOutcome.failure(group.getLoadSql(), e.getMessage()));
            notifications.create(e.getMessage()).withType(Notifications.Type.ERROR).show();
        }
    }

    private void recordTest(TestOutcome outcome) {
        if (!entityStates.isNew(getEditedEntity())) {
            calcRunQueue.recordObjectLoadTest(getEditedEntity(), currentAuthentication.getUser().getUsername(), outcome);
        }
    }

    @Subscribe
    public void onValidation(final ValidationEvent event) {
        ObjectGroup group = getEditedEntity();
        if (group.getFillMode() == FillMode.AUTO && !StringUtils.hasText(group.getLoadSql())) {
            event.getErrors().add(messageBundle.getMessage("autoSqlRequired"));
        }
        if (group.getFillMode() == FillMode.AUTO && !StringUtils.hasText(group.getScheduleCron())) {
            event.getErrors().add(messageBundle.getMessage("autoScheduleRequired"));
        }
        if (StringUtils.hasText(group.getScheduleCron()) && !CronExpression.isValidExpression(group.getScheduleCron())) {
            event.getErrors().add(messageBundle.getMessage("scheduleInvalid"));
        }
        if (FormChecks.endsBeforeStart(group.getStartDate(), group.getEndDate())) {
            event.getErrors().add(messageBundle.getMessage("endBeforeStart"));
        }
        if (isOwnAncestor(group)) {
            event.getErrors().add(messageBundle.getMessage("parentCycle"));
        }
        boolean hasObjects = !entityStates.isNew(group) && countObjects(group) > 0;
        if (hasObjects && group.getFillMode() == FillMode.FOLDER) {
            event.getErrors().add(messageBundle.getMessage("folderWithObjects"));
        }
        if (hasObjects && loadedFillMode != null && loadedFillMode != group.getFillMode()) {
            event.getErrors().add(messageBundle.getMessage("fillModeLocked"));
        }
    }

    private boolean isOwnAncestor(ObjectGroup group) {
        ObjectGroup current = group.getParent();
        int depth = 0;
        while (current != null && depth++ < 100) {
            if (current.equals(group)) {
                return true;
            }
            current = dataManager.load(ObjectGroup.class).id(current.getId()).one().getParent();
        }
        return false;
    }

    private long countObjects(ObjectGroup group) {
        return dataManager.loadValue("select count(e) from AllocObject e where e.objectGroup = :group", Long.class)
                .parameter("group", group)
                .one();
    }

    private static Map<String, String> schedulePresets() {
        Map<String, String> presets = new LinkedHashMap<>();
        presets.put("0 0 6 * * ?", "scheduleDaily");
        presets.put("0 0 6 ? * MON", "scheduleWeekly");
        presets.put("0 0 7 1 * ?", "scheduleMonthly");
        return presets;
    }

    private static void bindCodeNames(JmixComboBox<String> field, List<CodeName> items) {
        Map<String, String> names = items.stream().collect(Collectors.toMap(CodeName::code, CodeName::name));
        field.setItems(items.stream().map(CodeName::code).toList());
        field.setItemLabelGenerator(code -> names.getOrDefault(code, code));
    }

}
