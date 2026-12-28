package uz.kapitalbank.allocation.view;

import com.vaadin.flow.component.html.Span;
import io.jmix.flowui.model.CollectionLoader;
import io.jmix.flowui.view.ViewControllerUtils;
import uz.kapitalbank.allocation.entity.User;
import java.util.List;
import com.vaadin.flow.component.Component;
import io.jmix.flowui.ViewNavigators;
import io.jmix.flowui.component.grid.DataGrid;
import io.jmix.flowui.kit.component.button.JmixButton;
import io.jmix.flowui.testassist.FlowuiTestAssistConfiguration;
import io.jmix.flowui.testassist.UiTest;
import io.jmix.flowui.testassist.UiTestUtils;
import io.jmix.flowui.view.View;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import uz.kapitalbank.allocation.AllocationApplication;
import uz.kapitalbank.allocation.entity.AllocObject;
import io.jmix.core.DataManager;
import io.jmix.flowui.component.combobox.EntityComboBox;
import uz.kapitalbank.allocation.entity.Metric;
import uz.kapitalbank.allocation.entity.ObjectGroup;
import uz.kapitalbank.allocation.view.allocmodel.AllocModelListView;
import uz.kapitalbank.allocation.view.allocresult.AllocResultListView;
import uz.kapitalbank.allocation.view.allocunallocated.AllocUnallocatedListView;
import uz.kapitalbank.allocation.view.calcperiod.CalcPeriodListView;
import uz.kapitalbank.allocation.view.calcrun.CalcRunListView;
import uz.kapitalbank.allocation.view.metric.MetricListView;
import uz.kapitalbank.allocation.view.metricgroup.MetricGroupListView;
import uz.kapitalbank.allocation.view.metrickind.MetricKindListView;
import uz.kapitalbank.allocation.view.objectkind.ObjectKindListView;
import uz.kapitalbank.allocation.view.metricvalue.MetricValueListView;
import uz.kapitalbank.allocation.view.metricvaluetype.MetricValueTypeListView;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import uz.kapitalbank.allocation.view.allocobject.AllocObjectDetailView;
import uz.kapitalbank.allocation.view.allocobject.AllocObjectListView;
import uz.kapitalbank.allocation.view.objectgroup.ObjectGroupDetailView;
import uz.kapitalbank.allocation.view.allocobject.ObjectPickerView;
import uz.kapitalbank.allocation.view.linkload.LinkLoadListView;
import uz.kapitalbank.allocation.view.linktype.LinkTypeListView;
import uz.kapitalbank.allocation.view.objectgroup.ObjectGroupListView;
import uz.kapitalbank.allocation.view.objectlink.ObjectLinkListView;

import static org.assertj.core.api.Assertions.assertThat;

@UiTest
@SpringBootTest(classes = {AllocationApplication.class, FlowuiTestAssistConfiguration.class})
@ActiveProfiles("test")
class AllocationViewsUiTest {

    @Autowired
    ViewNavigators viewNavigators;
    @Autowired
    DataManager dataManager;

    @ParameterizedTest
    @ValueSource(classes = {AllocObjectListView.class, ObjectGroupListView.class, ObjectLinkListView.class,
            MetricGroupListView.class, MetricListView.class, AllocModelListView.class, ObjectKindListView.class,
            MetricKindListView.class, LinkLoadListView.class})
    void listOpensCreateForm(Class<? extends View<?>> listViewClass) {
        View<?> listView = open(listViewClass);

        UiTestUtils.<JmixButton>getComponent(listView, "createButton").click();

        assertThat(UiTestUtils.<View<?>>getCurrentView()).isNotInstanceOf(listViewClass);
    }

    @ParameterizedTest
    @CsvSource({
            "uz.kapitalbank.allocation.view.allocobject.AllocObjectListView, allocObjectsDataGrid",
            "uz.kapitalbank.allocation.view.objectlink.ObjectLinkListView, objectLinksDataGrid",
            "uz.kapitalbank.allocation.view.metric.MetricListView, metricsDataGrid",
            "uz.kapitalbank.allocation.view.objectkind.ObjectKindListView, objectKindsDataGrid",
            "uz.kapitalbank.allocation.view.metrickind.MetricKindListView, metricKindsDataGrid",
            "uz.kapitalbank.allocation.view.allocmodel.AllocModelListView, allocModelsDataGrid"})
    void listOpensEditFormOfStoredRecord(Class<? extends View<?>> listViewClass, String gridId) {
        View<?> listView = open(listViewClass);
        DataGrid<Object> grid = UiTestUtils.getComponent(listView, gridId);

        grid.select(grid.getGenericDataView().getItems().findFirst().orElseThrow());
        UiTestUtils.<JmixButton>getComponent(listView, "editButton").click();

        assertThat(UiTestUtils.<View<?>>getCurrentView()).isNotInstanceOf(listViewClass);
    }

    @ParameterizedTest
    @ValueSource(classes = {CalcPeriodListView.class, MetricValueTypeListView.class, MetricValueListView.class,
            CalcRunListView.class, AllocResultListView.class, AllocUnallocatedListView.class,
            ObjectPickerView.class})
    void readOnlyListOpens(Class<? extends View<?>> listViewClass) {
        assertThat(open(listViewClass)).isInstanceOf(listViewClass);
    }

    @Test
    void storedModelWithMetricStepSavesUnchanged() {
        View<?> listView = open(AllocModelListView.class);
        DataGrid<Object> grid = UiTestUtils.getComponent(listView, "allocModelsDataGrid");

        grid.select(grid.getGenericDataView().getItems().findFirst().orElseThrow());
        UiTestUtils.<JmixButton>getComponent(listView, "editButton").click();
        UiTestUtils.<JmixButton>getComponent(UiTestUtils.<View<?>>getCurrentView(), "saveAndCloseButton").click();

        assertThat(UiTestUtils.<View<?>>getCurrentView()).isInstanceOf(AllocModelListView.class);
    }

    @Test
    void linkTypesAreReadOnly() {
        View<?> listView = open(LinkTypeListView.class);

        assertThat(listView.getContent().getChildren().flatMap(Component::getChildren)
                .map(component -> component.getId().orElse("")))
                .doesNotContain("createButton", "removeButton");
        assertThat(UiTestUtils.<JmixButton>getComponent(listView, "readButton")).isNotNull();
    }

    @Test
    void loadedObjectCannotBeRemovedFromList() {
        View<?> listView = open(AllocObjectListView.class);
        DataGrid<AllocObject> grid = UiTestUtils.getComponent(listView, "allocObjectsDataGrid");
        EntityComboBox<ObjectGroup> groupFilter = UiTestUtils.getComponent(listView, "groupFilterField");
        JmixButton removeButton = UiTestUtils.getComponent(listView, "removeButton");

        groupFilter.setValue(group("ATM_DN"));
        grid.select(grid.getGenericDataView().getItems().findFirst().orElseThrow());
        assertThat(removeButton.isEnabled()).isFalse();

        groupFilter.setValue(group("P2P"));
        grid.select(grid.getGenericDataView().getItems().findFirst().orElseThrow());
        assertThat(removeButton.isEnabled()).isTrue();
    }

    @Test
    void groupCardShowsMetricsOfTheGroup() {
        ObjectGroup groupWithMetric = dataManager.load(ObjectGroup.class)
                .query("select g from ObjectGroup g where exists (select m from Metric m where m.objectGroup = g)")
                .maxResults(1).one();

        View<?> card = openCard(ObjectGroup.class, groupWithMetric);

        assertThat(card).isInstanceOf(ObjectGroupDetailView.class);
        DataGrid<Object> metrics = UiTestUtils.getComponent(card, "metricsDataGrid");
        assertThat(metrics.getGenericDataView().getItems()).isNotEmpty();
    }

    @Test
    void autoGroupCardShowsHistoryOfItsQuery() {
        View<?> card = openCard(ObjectGroup.class, group("ATM_DN"));

        VerticalLayout history = UiTestUtils.getComponent(card, "historyBox");
        assertThat(history.getChildren().flatMap(Component::getChildren))
                .anyMatch(component -> component instanceof Grid<?>);
    }

    @Test
    void formulaMetricCardHidesDetailQueryAndScriptMetricCardShowsIt() {
        View<?> formulaCard = openCard(Metric.class, metric("ATM_P2P_SHARE"));
        assertThat(UiTestUtils.<Component>getComponent(formulaCard, "detailSqlField").isVisible()).isFalse();

        View<?> scriptCard = openCard(Metric.class, metric("ATM_P2P_CNT"));
        assertThat(UiTestUtils.<Component>getComponent(scriptCard, "detailSqlField").isVisible()).isTrue();
    }

    @Test
    void historyOfQueryTellsWhatChangedInVersion() {
        View<?> card = openCard(Metric.class, metric("ATM_P2P_CNT"));

        VerticalLayout history = UiTestUtils.getComponent(card, "historyBox");
        Grid<?> grid = history.getChildren().flatMap(Component::getChildren)
                .filter(Grid.class::isInstance).map(Grid.class::cast).findFirst().orElseThrow();
        assertThat(grid.getColumns()).hasSize(9);
    }

    @Test
    void objectCardShowsLinksThatBringAmountsToIt() {
        AllocObject atm = dataManager.load(AllocObject.class)
                .query("e.objectGroup = :group").parameter("group", group("ATM_DN")).maxResults(1).one();
        View<?> card = openCard(AllocObject.class, atm);

        assertThat(card).isInstanceOf(AllocObjectDetailView.class);
        DataGrid<Object> related = UiTestUtils.getComponent(card, "relatedDataGrid");
        assertThat(related.getGenericDataView().getItems()).isNotEmpty();
    }

    @Test
    void ownerFilterShowsObjectsThatTakeOwnerFromTheirGroup() {
        ObjectGroup owned = group("P2P");
        owned.setBusinessOwner(dataManager.load(User.class).query("e.username = :name").parameter("name", "admin").one());
        dataManager.save(owned);
        try {
            View<?> listView = open(AllocObjectListView.class);
            CollectionLoader<AllocObject> loader = ViewControllerUtils.getViewData(listView).getLoader("allocObjectsDl");
            loader.setParameter("businessOwner", "admin");
            loader.load();

            DataGrid<AllocObject> grid = UiTestUtils.getComponent(listView, "allocObjectsDataGrid");
            List<AllocObject> shown = grid.getGenericDataView().getItems().toList();
            assertThat(shown).isNotEmpty().allMatch(object -> object.getObjectGroup().equals(owned));
        } finally {
            ObjectGroup stored = dataManager.load(ObjectGroup.class).id(owned.getId()).one();
            stored.setBusinessOwner(null);
            dataManager.save(stored);
        }
    }

    @Test
    void donorCountColumnAndTotalsAreShownOnObjectsTab() {
        AllocObject product = dataManager.load(AllocObject.class)
                .query("e.objectGroup = :group").parameter("group", group("P2P")).maxResults(1).one();
        View<?> card = openCard(AllocObject.class, product);

        DataGrid<Object> related = UiTestUtils.getComponent(card, "relatedDataGrid");
        assertThat(related.getColumnByKey("donorCount")).isNotNull();
        assertThat(UiTestUtils.<Span>getComponent(card, "donorTotals").getText()).contains("Доноров по видам");
    }

    private ObjectGroup group(String code) {
        return dataManager.load(ObjectGroup.class).query("e.groupCode = :code").parameter("code", code).one();
    }

    private <E> View<?> openCard(Class<E> entityClass, E entity) {
        viewNavigators.detailView(UiTestUtils.getCurrentView(), entityClass).editEntity(entity).navigate();
        return UiTestUtils.getCurrentView();
    }

    private View<?> open(Class<? extends View<?>> viewClass) {
        viewNavigators.view(UiTestUtils.getCurrentView(), viewClass).navigate();
        return UiTestUtils.getCurrentView();
    }
    private Metric metric(String code) {
        return dataManager.load(Metric.class).query("e.metricCode = :code").parameter("code", code).one();
    }
}
