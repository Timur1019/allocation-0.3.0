package uz.kapitalbank.allocation.view.allocobject;

import uz.kapitalbank.allocation.service.DonorCounter;
import java.util.List;
import java.util.stream.Collectors;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.ClickEvent;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.data.renderer.Renderer;
import com.vaadin.flow.data.renderer.TextRenderer;
import io.jmix.core.TimeSource;
import io.jmix.flowui.DialogWindows;
import io.jmix.flowui.Notifications;
import io.jmix.flowui.component.checkbox.JmixCheckbox;
import io.jmix.flowui.component.grid.DataGrid;
import io.jmix.flowui.component.tabsheet.JmixTabSheet;
import io.jmix.flowui.model.CollectionContainer;
import io.jmix.flowui.view.Supply;
import uz.kapitalbank.allocation.entity.Metric;
import uz.kapitalbank.allocation.entity.MetricGrain;
import uz.kapitalbank.allocation.entity.ObjectLink;
import uz.kapitalbank.allocation.security.EntityPermissions;
import uz.kapitalbank.allocation.service.ObjectGroupHierarchy;
import uz.kapitalbank.allocation.view.CardPanels;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import io.jmix.core.FetchPlan;
import io.jmix.core.FluentLoader;
import uz.kapitalbank.allocation.entity.MetricValue;
import com.vaadin.flow.router.Route;
import io.jmix.core.DataManager;
import io.jmix.core.EntityStates;
import io.jmix.flowui.component.combobox.EntityComboBox;
import io.jmix.flowui.component.datepicker.TypedDatePicker;
import io.jmix.flowui.component.textfield.TypedTextField;
import io.jmix.flowui.view.EditedEntityContainer;
import io.jmix.flowui.view.MessageBundle;
import io.jmix.flowui.view.StandardDetailView;
import io.jmix.flowui.view.Subscribe;
import io.jmix.flowui.view.ViewComponent;
import io.jmix.flowui.view.ViewController;
import io.jmix.flowui.view.ViewDescriptor;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Autowired;
import uz.kapitalbank.allocation.entity.AllocObject;
import uz.kapitalbank.allocation.entity.FillMode;
import uz.kapitalbank.allocation.entity.ObjectGroup;
import uz.kapitalbank.allocation.view.FormChecks;
import uz.kapitalbank.allocation.view.main.MainView;

import java.time.LocalDate;

@Route(value = "alloc/objects/:id", layout = MainView.class)
@ViewController(id = "AllocObject.detail")
@ViewDescriptor(path = "allocObject-detail-view.xml")
@EditedEntityContainer("allocObjectDc")
public class AllocObjectDetailView extends StandardDetailView<AllocObject> {

    @ViewComponent
    private MessageBundle messageBundle;
    @ViewComponent
    private EntityComboBox<ObjectGroup> objectGroupField;
    @ViewComponent
    private TypedTextField<String> objectCodeField;
    @ViewComponent
    private TypedTextField<String> objectNameField;
    @ViewComponent
    private TypedDatePicker<LocalDate> startDateField;
    @ViewComponent
    private TypedDatePicker<LocalDate> endDateField;

    @Autowired
    private DataManager dataManager;
    @Autowired
    private EntityStates entityStates;

    private boolean loadedFromDwh;
    private Map<UUID, String> groupKindNames = Map.of();
    private DonorCounter.Counts donorCounts = new DonorCounter.Counts(Map.of(), Map.of());

    @ViewComponent
    private CollectionContainer<MetricValue> metricValuesDc;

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
    @Autowired
    private EntityPermissions entityPermissions;
    @Autowired
    private Notifications notifications;

    @Subscribe
    public void onReady(final ReadyEvent event) {
        loadedFromDwh = !entityStates.isNew(getEditedEntity())
                && fillModeOf(getEditedEntity().getObjectGroup()) == FillMode.AUTO;
        objectGroupField.setReadOnly(loadedFromDwh);
        objectCodeField.setReadOnly(loadedFromDwh);
        objectNameField.setReadOnly(loadedFromDwh);
        startDateField.setReadOnly(loadedFromDwh);
        endDateField.setReadOnly(loadedFromDwh);
        groupKindNames = objectGroupHierarchy.kindNames();
        initCardTabs();
        if (!entityStates.isNew(getEditedEntity())) {
            economicsBox.add(cardPanels.objectDashboard(getEditedEntity().getObjectCode()));
        }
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
        link.setToObject(getEditedEntity());
    }

    private ObjectGroup metricGroupOfCard() {
        return getEditedEntity().getObjectGroup();
    }

    private void loadLinks() {
        objectLinksDc.setItems(cardPanels.linksOf(getEditedEntity()));
    }

    private void loadRelatedLinks() {
        List<ObjectLink> links = cardPanels.incomingLinks(getEditedEntity(),
                objectGroupHierarchy.withAncestors(getEditedEntity().getObjectGroup().getId()), relatedActiveOn());
        donorCounts = donorCounter.count(links, timeSource.now().toLocalDate());
        relatedLinksDc.setItems(links);
        donorTotals.setText(donorCounts.byKind().isEmpty() ? "" : messageBundle.formatMessage("donorTotals",
                donorCounts.byKind().entrySet().stream()
                        .map(kind -> (kind.getKey().isEmpty() ? messageBundle.getMessage("noKind") : kind.getKey())
                                + " — " + kind.getValue())
                        .collect(Collectors.joining(", "))));
    }

    private void loadMetrics() {
        LocalDate period = metricsPeriodField.getValue();
        FluentLoader.ByQuery<MetricValue> loader = dataManager.load(MetricValue.class)
                .query("select e from MetricValue e where e.allocObject = :object"
                        + (period == null ? "" : " and e.periodStart = :period")
                        + " order by e.periodStart desc, e.metric.metricCode")
                .parameter("object", getEditedEntity());
        if (period != null) {
            loader.parameter("period", period.withDayOfMonth(1));
        }
        metricValuesDc.setItems(loader
                .fetchPlan(plan -> plan.addFetchPlan(FetchPlan.BASE).add("metric", metric -> metric
                        .addFetchPlan(FetchPlan.BASE).add("valueType", FetchPlan.INSTANCE_NAME)))
                .maxResults(500)
                .list());
    }

    @Subscribe
    public void onValidation(final ValidationEvent event) {
        AllocObject object = getEditedEntity();
        if (!loadedFromDwh && object.getObjectGroup() != null
                && fillModeOf(object.getObjectGroup()) != FillMode.MANUAL) {
            event.getErrors().add(messageBundle.getMessage("manualGroupRequired"));
        }
        if (FormChecks.endsBeforeStart(object.getStartDate(), object.getEndDate())) {
            event.getErrors().add(messageBundle.getMessage("endBeforeStart"));
        }
    }

    @Nullable
    private FillMode fillModeOf(@Nullable ObjectGroup group) {
        return group == null ? null : dataManager.load(ObjectGroup.class).id(group.getId()).one().getFillMode();
    }
}
