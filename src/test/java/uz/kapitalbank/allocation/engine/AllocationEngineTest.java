package uz.kapitalbank.allocation.engine;

import io.jmix.core.DataManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import uz.kapitalbank.allocation.entity.AllocModel;
import uz.kapitalbank.allocation.entity.AllocObject;
import uz.kapitalbank.allocation.entity.AllocResult;
import uz.kapitalbank.allocation.entity.AllocStep;
import uz.kapitalbank.allocation.entity.AllocUnallocated;
import uz.kapitalbank.allocation.entity.AmountSource;
import uz.kapitalbank.allocation.entity.CalcKind;
import uz.kapitalbank.allocation.entity.CalcPeriod;
import uz.kapitalbank.allocation.entity.CalcRun;
import uz.kapitalbank.allocation.entity.CalcRunStep;
import uz.kapitalbank.allocation.entity.FillMode;
import uz.kapitalbank.allocation.entity.LinkSide;
import uz.kapitalbank.allocation.entity.LinkType;
import uz.kapitalbank.allocation.entity.Metric;
import uz.kapitalbank.allocation.entity.MetricGrain;
import uz.kapitalbank.allocation.entity.MetricGroup;
import uz.kapitalbank.allocation.entity.MetricKind;
import uz.kapitalbank.allocation.entity.MetricValueType;
import uz.kapitalbank.allocation.entity.ModelStatus;
import uz.kapitalbank.allocation.entity.ObjectGroup;
import uz.kapitalbank.allocation.entity.ObjectLink;
import uz.kapitalbank.allocation.entity.ObjectLinkMember;
import uz.kapitalbank.allocation.entity.RunStatus;
import uz.kapitalbank.allocation.entity.StepStatus;
import uz.kapitalbank.allocation.entity.TriggerType;
import uz.kapitalbank.allocation.entity.UnallocatedReason;
import uz.kapitalbank.allocation.entity.WeightMode;
import uz.kapitalbank.allocation.integration.SqlQuery;
import uz.kapitalbank.allocation.integration.SqlQueryResult;
import uz.kapitalbank.allocation.integration.SqlQueryRunner;
import uz.kapitalbank.allocation.run.CalcRunQueue;
import uz.kapitalbank.allocation.run.CalcRunWorker;
import uz.kapitalbank.allocation.test_support.AuthenticatedAsAdmin;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@SpringBootTest
@ExtendWith(AuthenticatedAsAdmin.class)
@ActiveProfiles("test")
class AllocationEngineTest {

    static final LocalDate OCT_1 = LocalDate.of(2026, 10, 1);
    static final LocalDate OCT_31 = LocalDate.of(2026, 10, 31);
    static final LocalDate START = LocalDate.of(2025, 1, 1);
    static final int ATM_COUNT = 699;

    @Autowired
    DataManager dataManager;
    @Autowired
    CalcRunQueue queue;
    @Autowired
    CalcRunWorker worker;
    @MockitoBean
    SqlQueryRunner sqlQueryRunner;

    String suffix;
    ObjectGroup assets;
    ObjectGroup atms;
    ObjectGroup products;
    AllocObject software;
    AllocObject booth;
    AllocObject orphan;
    AllocObject firstAtm;
    AllocObject mobile;
    AllocObject other;
    Metric amortization;
    Metric byProduct;
    Map<String, List<Map<String, Object>>> sqlRows;

    @BeforeEach
    void setUp() {
        worker.processQueue();
        suffix = String.valueOf(System.nanoTime());
        assets = saveGroup("ASSETS");
        atms = saveGroup("ATMS");
        products = saveGroup("PRODUCTS");
        software = saveObject(assets, "SOFT");
        booth = saveObject(assets, "BOOTH");
        orphan = saveObject(assets, "ORPHAN");
        List<AllocObject> atmObjects = new ArrayList<>();
        for (int i = 1; i <= ATM_COUNT; i++) {
            AllocObject atm = dataManager.create(AllocObject.class);
            atm.setObjectGroup(atms);
            atm.setObjectCode("ATM%04d".formatted(i));
            atm.setObjectName("ATM " + i);
            atm.setStartDate(START);
            atmObjects.add(atm);
        }
        dataManager.save(atmObjects.toArray());
        firstAtm = atmObjects.getFirst();
        mobile = saveObject(products, "MOBILE");
        other = saveObject(products, "OTHER");

        amortization = saveMetric("AMORT", MetricGrain.OBJECT, assets, null, "amort");
        byProduct = saveMetric("BY_PRODUCT", MetricGrain.LINK, atms, products, "by_product");

        sqlRows = new HashMap<>();
        sqlRows.put("amort", List.of(objectRow("SOFT", "90000000"), objectRow("BOOTH", "150000"),
                objectRow("ORPHAN", "1000")));
        sqlRows.put("by_product", List.of(linkRow("ATM0001", "MOBILE", "3"), linkRow("ATM0001", "OTHER", "1")));
        when(sqlQueryRunner.run(any())).thenAnswer(invocation -> {
            SqlQuery query = invocation.getArgument(0);
            if (query == null) {
                return null;
            }
            List<Map<String, Object>> rows = sqlRows.get(query.sql());
            return new SqlQueryResult(new ArrayList<>(rows.getFirst().keySet()), rows, query.sql());
        });
    }

    @Test
    void equalWeightsGiveEachReceiverItsShareAndRoundingGoesToFirstByCode() {
        saveObjectLink(software, null, null, atms, WeightMode.EQUAL, null, null);
        AllocModel model = saveModel(step(1, assets, atms, AmountSource.METRIC, amortization));

        CalcRun run = runModel(model);

        assertThat(run.getStatus()).isEqualTo(RunStatus.SUCCESS);
        List<AllocResult> rows = results(model);
        assertThat(rows).hasSize(ATM_COUNT);
        assertThat(amountTo(rows, firstAtm)).isEqualByComparingTo("128758.72");
        assertThat(rows.stream().filter(row -> !row.getToObject().equals(firstAtm)).map(AllocResult::getAmount))
                .allSatisfy(amount -> assertThat(amount).isEqualByComparingTo("128755.36"));
        assertThat(total(rows)).isEqualByComparingTo("90000000.00");
    }

    @Test
    void donorsWithoutLinksOrWithPartialWeightsLeaveUnallocatedRest() {
        saveObjectLink(software, null, null, atms, WeightMode.EQUAL, null, null);
        saveObjectLink(booth, null, firstAtm, null, WeightMode.FIXED_PCT, "60", null);
        AllocModel model = saveModel(step(1, assets, atms, AmountSource.METRIC, amortization));

        CalcRun run = runModel(model);

        CalcRunStep step = steps(run).getFirst();
        assertThat(step.getStatus()).isEqualTo(StepStatus.WITH_REST);
        assertThat(step.getAmountSource()).isEqualByComparingTo("90151000.00");
        assertThat(step.getAmountAllocated()).isEqualByComparingTo("90090000.00");
        assertThat(step.getAmountUnallocated()).isEqualByComparingTo("61000.00");
        assertThat(step.getAmountAllocated().add(step.getAmountUnallocated())).isEqualByComparingTo(step.getAmountSource());
        Map<AllocObject, AllocUnallocated> rests = unallocated(model);
        assertThat(rests.get(booth).getReason()).isEqualTo(UnallocatedReason.WEIGHT_UNDER_100);
        assertThat(rests.get(booth).getAmountRest()).isEqualByComparingTo("60000.00");
        assertThat(rests.get(orphan).getReason()).isEqualTo(UnallocatedReason.NO_LINKS);
        assertThat(rests.get(orphan).getAmountRest()).isEqualByComparingTo("1000.00");
    }

    @Test
    void partialWeightOnGroupDistributesExactlyItsShare() {
        saveObjectLink(software, null, null, atms, WeightMode.FIXED_PCT, "50", null);
        AllocModel model = saveModel(step(1, assets, atms, AmountSource.METRIC, amortization));

        runModel(model);

        assertThat(total(results(model))).isEqualByComparingTo("45000000.00");
        assertThat(unallocated(model).get(software).getAmountRest()).isEqualByComparingTo("45000000.00");
    }

    @Test
    void linkLimitedToChosenReceiversSplitsEquallyBetweenThem() {
        ObjectLink link = saveObjectLink(software, null, null, products, WeightMode.EQUAL, null, null);
        saveMember(link, LinkSide.TO, mobile, null);
        AllocObject third = saveObject(products, "THIRD");
        saveMember(link, LinkSide.TO, third, null);
        AllocModel model = saveModel(step(1, assets, products, AmountSource.METRIC, amortization));

        runModel(model);

        List<AllocResult> rows = results(model);
        assertThat(rows).hasSize(2);
        assertThat(amountTo(rows, mobile)).isEqualByComparingTo("45000000.00");
        assertThat(amountTo(rows, third)).isEqualByComparingTo("45000000.00");
    }

    @Test
    void chosenReceiversTakeTheirOwnPercent() {
        ObjectLink link = saveObjectLink(software, null, null, products, WeightMode.FIXED_PCT, "90", null);
        saveMember(link, LinkSide.TO, mobile, "70");
        saveMember(link, LinkSide.TO, other, "20");
        AllocModel model = saveModel(step(1, assets, products, AmountSource.METRIC, amortization));

        runModel(model);

        List<AllocResult> rows = results(model);
        assertThat(amountTo(rows, mobile)).isEqualByComparingTo("63000000.00");
        assertThat(amountTo(rows, other)).isEqualByComparingTo("18000000.00");
        assertThat(unallocated(model).get(software).getAmountRest()).isEqualByComparingTo("9000000.00");
    }

    @Test
    void groupLinkLimitedToChosenDonorsSkipsOtherDonors() {
        ObjectLink link = saveObjectLink(null, assets, mobile, null, WeightMode.EQUAL, null, null);
        saveMember(link, LinkSide.FROM, booth, null);
        AllocModel model = saveModel(step(1, assets, products, AmountSource.METRIC, amortization));

        runModel(model);

        List<AllocResult> rows = results(model);
        assertThat(rows).hasSize(1);
        assertThat(rows.getFirst().getFromObject()).isEqualTo(booth);
        assertThat(total(rows)).isEqualByComparingTo("150000.00");
    }

    @Test
    void nextStepDistributesWhatCameToDonorsByPairMetric() {
        saveObjectLink(booth, null, firstAtm, null, WeightMode.FIXED_PCT, "100", null);
        saveObjectLink(null, atms, null, products, WeightMode.METRIC, null, byProduct);
        AllocModel model = saveModel(
                step(1, assets, atms, AmountSource.METRIC, amortization),
                step(2, atms, products, AmountSource.PREV_STEPS, null));

        runModel(model);

        List<AllocResult> second = results(model).stream().filter(row -> row.getStepNo() == 2).toList();
        assertThat(second).hasSize(2);
        assertThat(amountTo(second, mobile)).isEqualByComparingTo("112500.00");
        assertThat(amountTo(second, other)).isEqualByComparingTo("37500.00");
    }

    @Test
    void metricSumGivesEachReceiverExactlyItsValueAndLeavesRest() {
        saveObjectLink(null, atms, null, products, WeightMode.METRIC_SUM, null, byProduct);
        sqlRows.put("atm_cost", List.of(objectRow("ATM0001", "10")));
        Metric atmCost = saveMetric("ATM_COST", MetricGrain.OBJECT, atms, null, "atm_cost");
        AllocModel model = saveModel(step(1, atms, products, AmountSource.METRIC, atmCost));

        CalcRun run = runModel(model);

        List<AllocResult> rows = results(model);
        assertThat(amountTo(rows, mobile)).isEqualByComparingTo("3.00");
        assertThat(amountTo(rows, other)).isEqualByComparingTo("1.00");
        CalcRunStep step = steps(run).getFirst();
        assertThat(run.getStatus()).isEqualTo(RunStatus.SUCCESS);
        assertThat(step.getStatus()).isEqualTo(StepStatus.WITH_REST);
        assertThat(step.getAmountUnallocated()).isEqualByComparingTo("6.00");
        assertThat(step.getMessage()).contains("меньше").contains("ATM0001");
        assertThat(unallocated(model).get(firstAtm).getReason()).isEqualTo(UnallocatedReason.WEIGHT_UNDER_100);
    }

    @Test
    void metricSumOverDonorAmountWarnsAndLeavesNegativeRest() {
        saveObjectLink(null, atms, null, products, WeightMode.METRIC_SUM, null, byProduct);
        sqlRows.put("atm_cost", List.of(objectRow("ATM0001", "3")));
        Metric atmCost = saveMetric("ATM_COST", MetricGrain.OBJECT, atms, null, "atm_cost");
        AllocModel model = saveModel(step(1, atms, products, AmountSource.METRIC, atmCost));

        CalcRun run = runModel(model);

        assertThat(run.getStatus()).isEqualTo(RunStatus.SUCCESS);
        assertThat(total(results(model))).isEqualByComparingTo("4.00");
        CalcRunStep step = steps(run).getFirst();
        assertThat(step.getStatus()).isEqualTo(StepStatus.WITH_REST);
        assertThat(step.getAmountUnallocated()).isEqualByComparingTo("-1.00");
        assertThat(step.getMessage()).contains("больше").contains("ATM0001");
        AllocUnallocated rest = unallocated(model).get(firstAtm);
        assertThat(rest.getReason()).isEqualTo(UnallocatedReason.WEIGHT_OVER_100);
        assertThat(rest.getAmountRest()).isEqualByComparingTo("-1.00");
    }

    @Test
    void metricPercentIsTakenWithoutNormalization() {
        saveObjectLink(null, atms, null, products, WeightMode.METRIC_PCT, null, byProduct);
        sqlRows.put("atm_cost", List.of(objectRow("ATM0001", "1000")));
        Metric atmCost = saveMetric("ATM_COST", MetricGrain.OBJECT, atms, null, "atm_cost");
        AllocModel model = saveModel(step(1, atms, products, AmountSource.METRIC, atmCost));

        CalcRun run = runModel(model);

        List<AllocResult> rows = results(model);
        assertThat(amountTo(rows, mobile)).isEqualByComparingTo("30.00");
        assertThat(amountTo(rows, other)).isEqualByComparingTo("10.00");
        assertThat(steps(run).getFirst().getAmountUnallocated()).isEqualByComparingTo("960.00");
    }

    @Test
    void fixedSumIsSplitBetweenReceiversOfGroupToTheCent() {
        ObjectLink link = dataManager.create(ObjectLink.class);
        link.setLinkType(byCode(LinkType.class, "OBJECT_OBJECT"));
        link.setFromObject(booth);
        link.setToGroup(products);
        link.setWeightMode(WeightMode.FIXED_SUM);
        link.setWeightAmount(new BigDecimal("100.01"));
        link.setStartDate(START);
        dataManager.save(link);
        AllocModel model = saveModel(step(1, assets, products, AmountSource.METRIC, amortization));

        runModel(model);

        List<AllocResult> rows = results(model);
        assertThat(rows).hasSize(2);
        assertThat(total(rows)).isEqualByComparingTo("100.01");
        assertThat(unallocated(model).get(booth).getAmountRest()).isEqualByComparingTo("149899.99");
    }

    @Test
    void restObjectTakesWhatStepLeftAndNextStepPassesItOn() {
        saveObjectLink(booth, null, firstAtm, null, WeightMode.FIXED_PCT, "60", null);
        saveObjectLink(orphan, null, mobile, null, WeightMode.EQUAL, null, null);
        AllocStep first = step(1, assets, atms, AmountSource.METRIC, amortization);
        first.setRestObject(orphan);
        AllocModel model = saveModel(first,
                step(2, assets, products, AmountSource.PREV_STEPS, null));

        CalcRun run = runModel(model);

        List<AllocResult> rows = results(model);
        List<AllocResult> toPool = rows.stream().filter(row -> row.getStepNo() == 1 && row.getToObject().equals(orphan)).toList();
        assertThat(total(toPool)).isEqualByComparingTo("90060000.00");
        assertThat(toPool).allSatisfy(row -> assertThat(row.getObjectLink()).isNull());
        assertThat(unallocated(model).get(booth)).isNull();
        assertThat(unallocated(model).get(orphan).getAmountRest()).isEqualByComparingTo("1000.00");
        List<AllocResult> second = rows.stream().filter(row -> row.getStepNo() == 2).toList();
        assertThat(amountTo(second, mobile)).isEqualByComparingTo("90060000.00");
        assertThat(steps(run).get(1).getStatus()).isEqualTo(StepStatus.SUCCESS);
    }

    @Test
    void weightsOverHundredAreDistributedAndLeaveNegativeRest() {
        saveObjectLink(booth, null, firstAtm, null, WeightMode.FIXED_PCT, "100", null);
        saveObjectLink(booth, null, null, atms, WeightMode.FIXED_PCT, "50", null);
        AllocModel model = saveModel(step(1, assets, atms, AmountSource.METRIC, amortization));

        CalcRun run = runModel(model);

        assertThat(run.getStatus()).isEqualTo(RunStatus.SUCCESS);
        List<AllocResult> fromBooth = results(model).stream().filter(row -> row.getFromObject().equals(booth)).toList();
        assertThat(total(fromBooth)).isEqualByComparingTo("225000.00");
        CalcRunStep step = steps(run).getFirst();
        assertThat(step.getStatus()).isEqualTo(StepStatus.WITH_REST);
        assertThat(step.getMessage()).contains("больше").contains("BOOTH");
        AllocUnallocated rest = unallocated(model).get(booth);
        assertThat(rest.getReason()).isEqualTo(UnallocatedReason.WEIGHT_OVER_100);
        assertThat(rest.getAmountRest()).isEqualByComparingTo("-75000.00");
    }

    @Test
    void linksOfDifferentWeightModesTakeFromFullDonorAmountAndRestIsCountedOnce() {
        saveObjectLink(null, atms, null, products, WeightMode.METRIC_PCT, null, byProduct);
        saveObjectLink(firstAtm, null, mobile, null, WeightMode.FIXED_PCT, "50", null);
        ObjectLink fixedSum = dataManager.create(ObjectLink.class);
        fixedSum.setLinkType(byCode(LinkType.class, "OBJECT_OBJECT"));
        fixedSum.setFromObject(firstAtm);
        fixedSum.setToObject(other);
        fixedSum.setWeightMode(WeightMode.FIXED_SUM);
        fixedSum.setWeightAmount(new BigDecimal("100"));
        fixedSum.setStartDate(START);
        dataManager.save(fixedSum);
        sqlRows.put("atm_cost", List.of(objectRow("ATM0001", "1000")));
        Metric atmCost = saveMetric("ATM_COST", MetricGrain.OBJECT, atms, null, "atm_cost");
        AllocModel model = saveModel(step(1, atms, products, AmountSource.METRIC, atmCost));

        CalcRun run = runModel(model);

        List<AllocResult> rows = results(model);
        assertThat(amountTo(rows, mobile)).isEqualByComparingTo("530.00");
        assertThat(amountTo(rows, other)).isEqualByComparingTo("110.00");
        assertThat(steps(run).getFirst().getAmountUnallocated()).isEqualByComparingTo("360.00");
        assertThat(unallocated(model)).hasSize(1);
        assertThat(unallocated(model).get(firstAtm).getAmountRest()).isEqualByComparingTo("360.00");
    }

    @Test
    void recalculationReplacesResultOfThePeriod() {
        saveObjectLink(booth, null, firstAtm, null, WeightMode.FIXED_PCT, "100", null);
        AllocModel model = saveModel(step(1, assets, atms, AmountSource.METRIC, amortization));
        runModel(model);
        sqlRows.put("amort", List.of(objectRow("BOOTH", "200000")));

        CalcRun second = runModel(model);

        List<AllocResult> rows = results(model);
        assertThat(rows).hasSize(1);
        assertThat(rows.getFirst().getAmount()).isEqualByComparingTo("200000.00");
        assertThat(rows.getFirst().getRun()).isEqualTo(second);
    }

    @Test
    void negativeWeightMetricValueFailsControl() {
        saveObjectLink(booth, null, firstAtm, null, WeightMode.FIXED_PCT, "100", null);
        saveObjectLink(null, atms, null, products, WeightMode.METRIC, null, byProduct);
        sqlRows.put("by_product", List.of(linkRow("ATM0001", "MOBILE", "150"), linkRow("ATM0001", "OTHER", "-50")));
        AllocModel model = saveModel(
                step(1, assets, atms, AmountSource.METRIC, amortization),
                step(2, atms, products, AmountSource.PREV_STEPS, null));

        CalcRun run = runModel(model);

        assertThat(run.getStatus()).isEqualTo(RunStatus.CONTROL_FAILED);
        assertThat(run.getErrorText()).contains("OTHER");
        assertThat(steps(run).getLast().getStatus()).isEqualTo(StepStatus.CONTROL_FAILED);
        assertThat(results(model)).isEmpty();
    }

    @Test
    void laterStepTakesOnlyWhatWasNotPassedOn() {
        saveObjectLink(booth, null, firstAtm, null, WeightMode.FIXED_PCT, "100", null);
        saveObjectLink(null, atms, null, products, WeightMode.METRIC, null, byProduct);
        saveObjectLink(mobile, null, other, null, WeightMode.FIXED_PCT, "100", null);
        AllocModel model = saveModel(
                step(1, assets, atms, AmountSource.METRIC, amortization),
                step(2, atms, products, AmountSource.PREV_STEPS, null),
                step(3, null, products, AmountSource.PREV_STEPS, null));

        CalcRun run = runModel(model);

        CalcRunStep third = steps(run).get(2);
        assertThat(third.getAmountSource()).isEqualByComparingTo("150000.00");
        assertThat(third.getAmountAllocated()).isEqualByComparingTo("112500.00");
        assertThat(third.getAmountUnallocated()).isEqualByComparingTo("37500.00");
    }

    @Test
    void amountMetricOfWrongGranularityFailsRun() {
        AllocModel model = saveModel(step(1, assets, atms, AmountSource.METRIC, byProduct));

        CalcRun run = runModel(model);

        assertThat(run.getStatus()).isEqualTo(RunStatus.FAILED);
        assertThat(results(model)).isEmpty();
    }

    @Test
    void anotherPeriodOfModelIsQueuedSeparately() {
        AllocModel model = saveModel(step(1, assets, atms, AmountSource.METRIC, amortization));
        LocalDate sep1 = OCT_1.minusMonths(1);

        CalcRun october = queue.enqueueModel(model, OCT_1, OCT_31, TriggerType.MANUAL, "admin");
        CalcRun octoberAgain = queue.enqueueModel(model, OCT_1, OCT_31, TriggerType.MANUAL, "admin");
        CalcRun september = queue.enqueueModel(model, sep1, OCT_1.minusDays(1), TriggerType.MANUAL, "admin");

        assertThat(octoberAgain).isEqualTo(october);
        assertThat(september).isNotEqualTo(october);
        worker.processQueue();
    }

    private CalcRun runModel(AllocModel model) {
        CalcRun run = queue.enqueueModel(model, OCT_1, OCT_31, TriggerType.MANUAL, "admin");
        worker.processQueue();
        return dataManager.load(CalcRun.class).id(run.getId()).one();
    }

    private List<AllocResult> results(AllocModel model) {
        return dataManager.load(AllocResult.class)
                .query("select e from AllocResult e where e.model = :model")
                .parameter("model", model)
                .fetchPlan(plan -> plan.addFetchPlan("_base").add("toObject", "_base").add("objectLink", "_instance_name")
                        .add("run", "_instance_name"))
                .list();
    }

    private Map<AllocObject, AllocUnallocated> unallocated(AllocModel model) {
        Map<AllocObject, AllocUnallocated> result = new HashMap<>();
        dataManager.load(AllocUnallocated.class)
                .query("select e from AllocUnallocated e where e.model = :model")
                .parameter("model", model)
                .fetchPlan(plan -> plan.addFetchPlan("_base").add("fromObject", "_base"))
                .list()
                .forEach(row -> result.put(row.getFromObject(), row));
        return result;
    }

    private List<CalcRunStep> steps(CalcRun run) {
        return dataManager.load(CalcRunStep.class)
                .query("select e from CalcRunStep e where e.run = :run order by e.stepNo")
                .parameter("run", run)
                .list();
    }

    private static BigDecimal amountTo(List<AllocResult> rows, AllocObject receiver) {
        return rows.stream().filter(row -> row.getToObject().equals(receiver)).map(AllocResult::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static BigDecimal total(List<AllocResult> rows) {
        return rows.stream().map(AllocResult::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private AllocModel saveModel(AllocStep... steps) {
        AllocModel model = dataManager.create(AllocModel.class);
        model.setModelCode("M_" + suffix);
        model.setModelName("Тестовая модель");
        model.setCalcPeriod(byCode(CalcPeriod.class, "MONTH"));
        model.setStatus(ModelStatus.ACTIVE);
        model.setStartDate(START);
        List<Object> toSave = new ArrayList<>(List.of(model));
        for (AllocStep step : steps) {
            step.setModel(model);
            toSave.add(step);
        }
        dataManager.save(toSave.toArray());
        return model;
    }

    private AllocStep step(int stepNo, ObjectGroup fromGroup, ObjectGroup toGroup,
                           AmountSource amountSource, Metric metric) {
        AllocStep step = dataManager.create(AllocStep.class);
        step.setStepNo(stepNo);
        step.setStepName("Шаг " + stepNo);
        step.setFromGroup(fromGroup);
        step.setToGroup(toGroup);
        step.setAmountSource(amountSource);
        step.setAmountMetric(metric);
        return step;
    }

    private ObjectLink saveObjectLink(AllocObject fromObject, ObjectGroup fromGroup, AllocObject toObject,
                                      ObjectGroup toGroup, WeightMode mode, String pct, Metric metric) {
        ObjectLink link = dataManager.create(ObjectLink.class);
        link.setLinkType(byCode(LinkType.class, "OBJECT_OBJECT"));
        link.setFromObject(fromObject);
        link.setFromGroup(fromGroup);
        link.setToObject(toObject);
        link.setToGroup(toGroup);
        link.setWeightMode(mode);
        link.setWeightPct(pct == null ? null : new BigDecimal(pct));
        link.setWeightMetric(metric);
        link.setStartDate(START);
        return dataManager.save(link);
    }

    private void saveMember(ObjectLink link, LinkSide side, AllocObject object, String pct) {
        ObjectLinkMember member = dataManager.create(ObjectLinkMember.class);
        member.setLink(link);
        member.setSide(side);
        member.setAllocObject(object);
        member.setWeightPct(pct == null ? null : new BigDecimal(pct));
        dataManager.save(member);
    }

    private Metric saveMetric(String code, MetricGrain grain, ObjectGroup objectGroup, ObjectGroup linkedGroup, String sql) {
        Metric metric = dataManager.create(Metric.class);
        metric.setMetricCode(code + "_" + suffix);
        metric.setMetricName(code);
        metric.setMetricGroup(dataManager.load(MetricGroup.class).all().list().getFirst());
        metric.setValueType(byCode(MetricValueType.class, "AMOUNT"));
        metric.setMetricKind(byCode(MetricKind.class, "COST"));
        metric.setCalcPeriod(byCode(CalcPeriod.class, "MONTH"));
        metric.setGrain(grain);
        metric.setObjectGroup(objectGroup);
        metric.setLinkedGroup(linkedGroup);
        metric.setCalcKind(CalcKind.SCRIPT);
        metric.setValueSql(sql);
        metric.setStartDate(START);
        return dataManager.save(metric);
    }

    private <T> T byCode(Class<T> entityClass, String code) {
        return dataManager.load(entityClass).query("e.code = :code").parameter("code", code).one();
    }

    private ObjectGroup saveGroup(String code) {
        ObjectGroup group = dataManager.create(ObjectGroup.class);
        group.setGroupCode(code + "_" + suffix);
        group.setGroupName(code);
        group.setFillMode(FillMode.MANUAL);
        group.setStartDate(START);
        return dataManager.save(group);
    }

    private AllocObject saveObject(ObjectGroup group, String code) {
        AllocObject object = dataManager.create(AllocObject.class);
        object.setObjectGroup(group);
        object.setObjectCode(code);
        object.setObjectName(code);
        object.setStartDate(START);
        return dataManager.save(object);
    }

    private static Map<String, Object> objectRow(String code, String value) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("object_code", code);
        row.put("period_start", OCT_1);
        row.put("val", new BigDecimal(value));
        return row;
    }

    private static Map<String, Object> linkRow(String code, String linkedCode, String value) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("object_code", code);
        row.put("linked_object_code", linkedCode);
        row.put("period_start", OCT_1);
        row.put("val", new BigDecimal(value));
        return row;
    }
}
