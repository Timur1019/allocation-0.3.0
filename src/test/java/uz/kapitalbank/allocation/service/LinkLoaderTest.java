package uz.kapitalbank.allocation.service;

import io.jmix.core.DataManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import uz.kapitalbank.allocation.entity.AllocObject;
import uz.kapitalbank.allocation.entity.LinkLoad;
import uz.kapitalbank.allocation.entity.LinkOrigin;
import uz.kapitalbank.allocation.entity.LinkType;
import uz.kapitalbank.allocation.entity.ObjectGroup;
import uz.kapitalbank.allocation.entity.ObjectLink;
import uz.kapitalbank.allocation.entity.WeightMode;
import uz.kapitalbank.allocation.integration.DataSourceCatalog;
import uz.kapitalbank.allocation.integration.SqlQuery;
import uz.kapitalbank.allocation.integration.SqlQueryException;
import uz.kapitalbank.allocation.integration.SqlQueryResult;
import uz.kapitalbank.allocation.integration.SqlQueryRunner;
import uz.kapitalbank.allocation.test_support.AuthenticatedAsAdmin;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SpringBootTest
@ExtendWith(AuthenticatedAsAdmin.class)
@ActiveProfiles("test")
class LinkLoaderTest {

    static final LocalDate START = LocalDate.of(2025, 1, 1);

    @Autowired
    DataManager dataManager;
    @Autowired
    LinkLoader loader;
    @MockitoBean
    SqlQueryRunner sqlQueryRunner;

    ObjectGroup donors;
    ObjectGroup receivers;
    LinkLoad linkLoad;

    @BeforeEach
    void setUp() {
        donors = saveGroup("DONORS");
        receivers = saveGroup("RECEIVERS");
        saveObject(donors, "D1");
        saveObject(donors, "D2");
        saveObject(receivers, "R1");
        saveObject(receivers, "R2");

        linkLoad = dataManager.create(LinkLoad.class);
        linkLoad.setName("Тестовая автосвязь");
        linkLoad.setLinkType(dataManager.load(LinkType.class)
                .query("select e from LinkType e where e.code = 'OBJECT_OBJECT'").one());
        linkLoad.setFromGroup(donors);
        linkLoad.setToGroup(receivers);
        linkLoad.setWeightMode(WeightMode.FIXED_PCT);
        linkLoad.setWeightPct(new BigDecimal("50"));
        linkLoad.setLoadSql("select 1");
        linkLoad.setStartDate(START);
        linkLoad = dataManager.save(linkLoad);

        returnPairs("D1>R1", "D1>R2", "D2>R1");
    }

    @Test
    void previewCountsNewLinksWithoutSaving() {
        LinkLoadResult result = loader.preview(linkLoad);

        assertThat(result.created()).isEqualTo(3);
        assertThat(links()).isEmpty();
    }

    @Test
    void loadQueryRunsInStarRocks() {
        loader.preview(linkLoad);

        ArgumentCaptor<SqlQuery> query = ArgumentCaptor.forClass(SqlQuery.class);
        verify(sqlQueryRunner, atLeastOnce()).run(query.capture());
        assertThat(query.getValue().dataSourceCode()).isEqualTo(DataSourceCatalog.STARROCKS_SOURCE);
        assertThat(query.getValue().sql()).isEqualTo("select 1");
    }

    @Test
    void firstLoadCreatesAutomaticLinksFromStartDateOfLoad() {
        loader.load(linkLoad);

        Map<String, ObjectLink> links = links();
        assertThat(links).containsOnlyKeys("D1>R1", "D1>R2", "D2>R1");
        ObjectLink link = links.get("D1>R1");
        assertThat(link.getOrigin()).isEqualTo(LinkOrigin.AUTO);
        assertThat(link.getStartDate()).isEqualTo(START);
        assertThat(link.getWeightMode()).isEqualTo(WeightMode.FIXED_PCT);
        assertThat(link.getWeightPct()).isEqualByComparingTo("50");
        assertThat(link.getSysCode()).isNotNull();
        LinkLoad reloaded = dataManager.load(LinkLoad.class).id(linkLoad.getId()).one();
        assertThat(reloaded.getLastSyncStatus()).isEqualTo(LinkLoader.STATUS_SUCCESS);
    }

    @Test
    void missingPairIsClosedAndReturnedPairIsReopened() {
        loader.load(linkLoad);
        returnPairs("D1>R1");

        LinkLoadResult closing = loader.load(linkLoad);

        assertThat(closing.closed()).isEqualTo(2);
        assertThat(links().get("D2>R1").getEndDate()).isNotNull();
        assertThat(links().get("D1>R1").getEndDate()).isNull();

        returnPairs("D1>R1", "D2>R1");

        LinkLoadResult reopening = loader.load(linkLoad);

        assertThat(reopening.reopened()).isEqualTo(1);
        assertThat(links().get("D2>R1").getEndDate()).isNull();
    }

    @Test
    void pairReturnedAfterGapGetsNewLinkAndKeepsClosedPeriod() {
        loader.load(linkLoad);
        ObjectLink closed = links().get("D2>R1");
        LocalDate closedOn = LocalDate.now().minusDays(10);
        closed.setEndDate(closedOn);
        dataManager.save(closed);

        LinkLoadResult reopening = loader.load(linkLoad);

        assertThat(reopening.reopened()).isEqualTo(1);
        assertThat(dataManager.load(ObjectLink.class).id(closed.getId()).one().getEndDate()).isEqualTo(closedOn);
        ObjectLink current = links().get("D2>R1");
        assertThat(current.getId()).isNotEqualTo(closed.getId());
        assertThat(current.getStartDate()).isEqualTo(LocalDate.now());
        assertThat(current.getEndDate()).isNull();
    }

    @Test
    void changedWeightOfLoadUpdatesItsLinks() {
        loader.load(linkLoad);
        linkLoad = dataManager.load(LinkLoad.class).id(linkLoad.getId()).one();
        linkLoad.setWeightPct(new BigDecimal("25"));
        linkLoad = dataManager.save(linkLoad);

        LinkLoadResult result = loader.load(linkLoad);

        assertThat(result.updated()).isEqualTo(3);
        assertThat(links().values()).allSatisfy(link -> assertThat(link.getWeightPct()).isEqualByComparingTo("25"));
    }

    @Test
    void unknownCodesDuplicatesAndManualLinksAreReportedAsErrors() {
        ObjectLink manual = dataManager.create(ObjectLink.class);
        manual.setLinkType(linkLoad.getLinkType());
        manual.setFromObject(object(donors, "D2"));
        manual.setToObject(object(receivers, "R2"));
        manual.setWeightMode(WeightMode.EQUAL);
        manual.setStartDate(START);
        dataManager.save(manual);
        returnPairs("D1>R1", "D1>R1", "D9>R1", "D1>R9", ">R1", "D2>R2");

        LinkLoadResult result = loader.load(linkLoad);

        assertThat(result.created()).isEqualTo(1);
        assertThat(result.errors()).isEqualTo(5);
        assertThat(links()).containsOnlyKeys("D1>R1");
    }

    @Test
    void queryWithoutMandatoryColumnsIsRejected() {
        when(sqlQueryRunner.run(any())).thenReturn(new SqlQueryResult(List.of("from_code"), List.of(), "select 1"));

        assertThatThrownBy(() -> loader.load(linkLoad)).isInstanceOf(SqlQueryException.class);

        LinkLoad reloaded = dataManager.load(LinkLoad.class).id(linkLoad.getId()).one();
        assertThat(reloaded.getLastSyncStatus()).isEqualTo(LinkLoader.STATUS_FAILED);
    }

    private void returnPairs(String... pairs) {
        List<Map<String, Object>> rows = Arrays.stream(pairs)
                .map(pair -> pair.split(">", -1))
                .map(codes -> Map.<String, Object>of("from_code", codes[0], "to_code", codes[1]))
                .toList();
        when(sqlQueryRunner.run(any())).thenReturn(
                new SqlQueryResult(List.of("from_code", "to_code"), rows, "select 1"));
    }

    private Map<String, ObjectLink> links() {
        return dataManager.load(ObjectLink.class)
                .query("select e from ObjectLink e where e.linkLoad = :load")
                .parameter("load", linkLoad)
                .fetchPlan(plan -> plan.addFetchPlan("_base").add("fromObject", "_base").add("toObject", "_base"))
                .list()
                .stream()
                .collect(Collectors.toMap(
                        link -> link.getFromObject().getObjectCode() + ">" + link.getToObject().getObjectCode(),
                        link -> link,
                        (left, right) -> left.getStartDate().isAfter(right.getStartDate()) ? left : right));
    }

    private AllocObject object(ObjectGroup group, String code) {
        return dataManager.load(AllocObject.class)
                .query("select e from AllocObject e where e.objectGroup = :group and e.objectCode = :code")
                .parameter("group", group)
                .parameter("code", code)
                .one();
    }

    private ObjectGroup saveGroup(String code) {
        ObjectGroup group = dataManager.create(ObjectGroup.class);
        group.setGroupCode(code + "_" + System.nanoTime());
        group.setGroupName(code);
        return dataManager.save(group);
    }

    private void saveObject(ObjectGroup group, String code) {
        AllocObject object = dataManager.create(AllocObject.class);
        object.setObjectGroup(group);
        object.setObjectCode(code);
        object.setObjectName(code);
        object.setStartDate(START);
        dataManager.save(object);
    }
}
