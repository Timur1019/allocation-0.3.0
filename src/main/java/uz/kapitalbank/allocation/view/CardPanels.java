package uz.kapitalbank.allocation.view;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.html.Paragraph;
import io.jmix.core.DataManager;
import io.jmix.core.FetchPlan;
import io.jmix.core.FetchPlanBuilder;
import io.jmix.core.FluentLoader;
import io.jmix.core.Messages;
import io.jmix.flowui.UiComponents;
import io.jmix.superset.SupersetProperties;
import io.jmix.supersetflowui.component.SupersetDashboard;
import io.jmix.supersetflowui.component.dataconstraint.DatasetConstraint;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.util.StringUtils;
import uz.kapitalbank.allocation.entity.AllocObject;
import uz.kapitalbank.allocation.entity.ObjectGroup;
import uz.kapitalbank.allocation.entity.ObjectLink;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Data and components shared by the tabs of the object card and the object group card.
 */
@org.springframework.stereotype.Component("alloc_CardPanels")
@EnableConfigurationProperties(DashboardSettings.class)
public class CardPanels {

    private static final Pattern COLUMN_NAME = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*(\\.[A-Za-z_][A-Za-z0-9_]*)?");
    private static final String LINKS = "select e from ObjectLink e where %s order by e.sysCode";

    private final DataManager dataManager;
    private final Messages messages;
    private final UiComponents uiComponents;
    private final SupersetProperties supersetProperties;
    private final DashboardSettings dashboardSettings;

    public CardPanels(DataManager dataManager, Messages messages, UiComponents uiComponents,
                      SupersetProperties supersetProperties, DashboardSettings dashboardSettings) {
        this.dataManager = dataManager;
        this.messages = messages;
        this.uiComponents = uiComponents;
        this.supersetProperties = supersetProperties;
        this.dashboardSettings = dashboardSettings;
    }

    /**
     * @param receiver  receiving object, or {@code null} for the card of a group
     * @param groupIds  the receiving group with its ancestors
     * @param activeOn  date the links must be active on, or {@code null} for all links
     * @return links whose amounts come to the receiver, directly or through its groups
     */
    public List<ObjectLink> incomingLinks(@Nullable AllocObject receiver, Collection<UUID> groupIds,
                                          @Nullable LocalDate activeOn) {
        String where = (receiver == null ? "e.toGroup.id in :groupIds"
                : "(e.toObject = :receiver or e.toGroup.id in :groupIds)")
                + (activeOn == null ? ""
                : " and e.startDate <= :activeOn and (e.endDate is null or e.endDate >= :activeOn)");
        FluentLoader.ByQuery<ObjectLink> loader = dataManager.load(ObjectLink.class)
                .query(LINKS.formatted(where))
                .parameter("groupIds", groupIds);
        if (receiver != null) {
            loader.parameter("receiver", receiver);
        }
        if (activeOn != null) {
            loader.parameter("activeOn", activeOn);
        }
        return loader.fetchPlan(CardPanels::linkFetchPlan).list();
    }

    public List<ObjectLink> linksOf(AllocObject object) {
        return dataManager.load(ObjectLink.class)
                .query(LINKS.formatted("e.fromObject = :object or e.toObject = :object"))
                .parameter("object", object)
                .fetchPlan(CardPanels::linkFetchPlan)
                .list();
    }

    public List<ObjectLink> linksOf(ObjectGroup group) {
        return dataManager.load(ObjectLink.class)
                .query(LINKS.formatted("e.fromGroup = :group or e.toGroup = :group"))
                .parameter("group", group)
                .fetchPlan(CardPanels::linkFetchPlan)
                .list();
    }

    /**
     * @return embedded dashboard limited to the object, or a hint when the dashboard is not set up
     */
    public Component objectDashboard(@Nullable String objectCode) {
        return dashboard(dashboardSettings.object(), objectCode);
    }

    /**
     * @return embedded dashboard limited to the object group, or a hint when the dashboard is not set up
     */
    public Component groupDashboard(@Nullable String groupCode) {
        return dashboard(dashboardSettings.group(), groupCode);
    }

    private static void linkFetchPlan(FetchPlanBuilder plan) {
        plan.addFetchPlan(FetchPlan.BASE)
                .add("linkType", FetchPlan.INSTANCE_NAME)
                .add("fromObject", object -> object.addFetchPlan(FetchPlan.INSTANCE_NAME)
                        .add("objectKind", FetchPlan.INSTANCE_NAME)
                        .add("objectGroup", FetchPlan.INSTANCE_NAME))
                .add("fromGroup", FetchPlan.INSTANCE_NAME)
                .add("toObject", FetchPlan.INSTANCE_NAME)
                .add("toGroup", FetchPlan.INSTANCE_NAME)
                .add("weightMetric", FetchPlan.INSTANCE_NAME);
    }

    private Component dashboard(DashboardSettings.Card card, @Nullable String code) {
        if (!StringUtils.hasText(supersetProperties.getUrl()) || !StringUtils.hasText(card.embeddedId())
                || !StringUtils.hasText(code)) {
            return new Paragraph(messages.getMessage(CardPanels.class, "dashboardNotConfigured"));
        }
        if (!COLUMN_NAME.matcher(card.codeColumn()).matches()) {
            return new Paragraph(messages.formatMessage(CardPanels.class, "dashboardColumnInvalid",
                    card.codeColumn()));
        }
        String clause = card.codeColumn() + " = '" + code.replace("'", "''") + "'";
        List<DatasetConstraint> constraints = card.datasetIds().stream()
                .map(datasetId -> new DatasetConstraint(datasetId, clause))
                .toList();
        SupersetDashboard dashboard = uiComponents.create(SupersetDashboard.class);
        dashboard.setDatasetConstraintsProvider(() -> constraints);
        dashboard.setEmbeddedId(card.embeddedId());
        dashboard.setWidthFull();
        dashboard.setHeight("48em");
        return dashboard;
    }
}
