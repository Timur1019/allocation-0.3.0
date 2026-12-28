package uz.kapitalbank.allocation.view;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.datepicker.DatePicker;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H5;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Pre;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import io.jmix.core.AccessManager;
import io.jmix.core.DataManager;
import io.jmix.core.Metadata;
import io.jmix.core.Messages;
import io.jmix.core.accesscontext.CrudEntityContext;
import io.jmix.core.metamodel.datatype.DatatypeFormatter;
import io.jmix.flowui.Dialogs;
import io.jmix.flowui.Notifications;
import org.jspecify.annotations.Nullable;
import org.springframework.util.StringUtils;
import uz.kapitalbank.allocation.entity.LinkLoad;
import uz.kapitalbank.allocation.entity.Metric;
import uz.kapitalbank.allocation.entity.ObjectGroup;
import uz.kapitalbank.allocation.entity.QueryOwnerType;
import uz.kapitalbank.allocation.entity.QueryVersion;
import uz.kapitalbank.allocation.integration.DataSourceCatalog;
import uz.kapitalbank.allocation.integration.SqlQuery;
import uz.kapitalbank.allocation.integration.SqlQueryException;
import uz.kapitalbank.allocation.integration.SqlQueryResult;
import uz.kapitalbank.allocation.integration.SqlQueryRunner;
import uz.kapitalbank.allocation.metric.FormulaBreakdown;
import uz.kapitalbank.allocation.service.QueryVersionRecorder;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;
import java.util.UUID;

/**
 * Shared pieces of the forms that own queries: the history of query versions and the result of a detail query.
 */
@org.springframework.stereotype.Component("alloc_QueryPanels")
public class QueryPanels {

    public static final int DETAIL_ROWS = 200;

    private final DataManager dataManager;
    private final SqlQueryRunner sqlQueryRunner;
    private final Messages messages;
    private final Dialogs dialogs;
    private final Notifications notifications;
    private final DatatypeFormatter formatter;
    private final QueryVersionRecorder versionRecorder;
    private final AccessManager accessManager;
    private final Metadata metadata;

    public QueryPanels(DataManager dataManager, SqlQueryRunner sqlQueryRunner, Messages messages, Dialogs dialogs,
                       Notifications notifications, DatatypeFormatter formatter,
                       QueryVersionRecorder versionRecorder, AccessManager accessManager, Metadata metadata) {
        this.versionRecorder = versionRecorder;
        this.accessManager = accessManager;
        this.metadata = metadata;
        this.dataManager = dataManager;
        this.sqlQueryRunner = sqlQueryRunner;
        this.messages = messages;
        this.dialogs = dialogs;
        this.notifications = notifications;
        this.formatter = formatter;
    }

    /**
     * @return table of the saved versions of the owner, newest first; a version opens read-only, and a user
     * allowed to edit the owner can move the date a version starts from
     */
    public Component history(QueryOwnerType ownerType, UUID ownerId) {
        List<QueryVersion> versions = new ArrayList<>(loadVersions(ownerType, ownerId));
        Grid<QueryVersion> grid = new Grid<>();
        grid.addColumn(QueryVersion::getVersionNo).setHeader(message("version")).setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(version -> formatter.formatLocalDate(version.getValidFrom()))
                .setHeader(message("validFrom")).setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(version -> version.getValidTo() == null ? "" : formatter.formatLocalDate(version.getValidTo()))
                .setHeader(message("validTo")).setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(QueryVersion::getCreatedBy).setHeader(message("author")).setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(version -> changeSummary(version, previousOf(versions, version)))
                .setHeader(message("changed")).setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(version -> firstLine(Stream.of(version.getQueryText(), version.getFormula())
                        .filter(Objects::nonNull).findFirst().orElse("")))
                .setHeader(message("text")).setFlexGrow(1);
        grid.addColumn(version -> firstLine(Objects.requireNonNullElse(version.getDetailSql(), "")))
                .setHeader(message("detailSql")).setFlexGrow(1);
        grid.addComponentColumn(version -> new Button(message("open"),
                        click -> showVersion(version, previousOf(versions, version))))
                .setAutoWidth(true).setFlexGrow(0);
        if (canEdit(ownerType)) {
            grid.addComponentColumn(version -> new Button(message("moveStart"), click -> askStart(version, () -> {
                versions.clear();
                versions.addAll(loadVersions(ownerType, ownerId));
                grid.setItems(versions);
            }))).setAutoWidth(true).setFlexGrow(0);
        }
        grid.setItems(versions);
        grid.setAllRowsVisible(true);
        grid.setWidthFull();
        VerticalLayout layout = new VerticalLayout(new H5(message("history")),
                versions.isEmpty() ? new Paragraph(message("noHistory")) : grid);
        layout.setPadding(false);
        layout.setWidthFull();
        return layout;
    }

    private List<QueryVersion> loadVersions(QueryOwnerType ownerType, UUID ownerId) {
        return dataManager.load(QueryVersion.class)
                .query("select e from QueryVersion e where e.ownerType = :ownerType and e.ownerId = :ownerId"
                        + " order by e.versionNo desc")
                .parameter("ownerType", ownerType.getId())
                .parameter("ownerId", ownerId)
                .list();
    }

    private boolean canEdit(QueryOwnerType ownerType) {
        Class<?> ownerClass = switch (ownerType) {
            case METRIC -> Metric.class;
            case OBJECT_GROUP -> ObjectGroup.class;
            case LINK_LOAD -> LinkLoad.class;
        };
        CrudEntityContext context = new CrudEntityContext(metadata.getClass(ownerClass));
        accessManager.applyRegisteredConstraints(context);
        return context.isUpdatePermitted();
    }

    private void askStart(QueryVersion version, Runnable onMoved) {
        DatePicker startField = new DatePicker(message("validFrom"), version.getValidFrom());
        Dialog dialog = new Dialog();
        dialog.setHeaderTitle(messages.formatMessage(QueryPanels.class, "moveStartHeader", version.getVersionNo()));
        dialog.add(new VerticalLayout(new Paragraph(message("moveStartHint")), startField));
        Button save = new Button(message("moveStartSave"), click -> {
            if (startField.getValue() == null) {
                return;
            }
            try {
                versionRecorder.moveStart(version, startField.getValue());
            } catch (IllegalArgumentException e) {
                notifications.create(message("moveStartOutOfRange")).withType(Notifications.Type.WARNING).show();
                return;
            }
            dialog.close();
            onMoved.run();
        });
        dialog.getFooter().add(new Button(message("moveStartCancel"), click -> dialog.close()), save);
        dialog.open();
    }

    /**
     * Runs the detail query and shows its first rows; reports a query failure as a notification.
     */
    public void showDetail(@Nullable String detailSql, Map<String, Object> parameters) {
        if (!StringUtils.hasText(detailSql)) {
            notifications.show(message("detailSqlRequired"));
            return;
        }
        try {
            SqlQueryResult result = sqlQueryRunner.run(new SqlQuery(DataSourceCatalog.STARROCKS_SOURCE, detailSql,
                    parameters, SqlQuery.CHECK_TIMEOUT, DETAIL_ROWS));
            showTable(result.columns(), result.rows());
        } catch (SqlQueryException e) {
            notifications.create(e.getMessage()).withType(Notifications.Type.ERROR).show();
        }
    }

    /**
     * Shows the stored operand values and the result of a formula metric, first rows only.
     */
    public void showFormulaDetail(FormulaBreakdown breakdown) {
        String objectColumn = message("breakdownObject");
        String linkedObjectColumn = message("breakdownLinkedObject");
        String periodColumn = message("breakdownPeriod");
        String resultColumn = message("breakdownResult");
        boolean hasObjects = breakdown.rows().stream().anyMatch(row -> row.objectCode() != null);
        boolean hasLinkedObjects = breakdown.rows().stream().anyMatch(row -> row.linkedObjectCode() != null);
        List<String> columns = new ArrayList<>();
        columns.add(periodColumn);
        if (hasObjects) {
            columns.add(objectColumn);
        }
        if (hasLinkedObjects) {
            columns.add(linkedObjectColumn);
        }
        columns.addAll(breakdown.operandCodes());
        columns.add(resultColumn);
        List<Map<String, Object>> rows = breakdown.rows().stream()
                .limit(DETAIL_ROWS)
                .map(row -> {
                    Map<String, Object> cells = new HashMap<>();
                    cells.put(periodColumn, formatter.formatLocalDate(row.periodStart()));
                    cells.put(objectColumn, row.objectCode());
                    cells.put(linkedObjectColumn, row.linkedObjectCode());
                    row.operands().forEach((code, value) -> cells.put(code, plain(value)));
                    cells.put(resultColumn, row.result() == null ? message("breakdownNoResult") : plain(row.result()));
                    return cells;
                })
                .toList();
        showTable(columns, rows);
    }

    private void showTable(List<String> columns, List<Map<String, Object>> rows) {
        Grid<Map<String, Object>> grid = new Grid<>();
        columns.forEach(column -> grid.addColumn(row -> Objects.toString(row.get(column), ""))
                .setHeader(column).setAutoWidth(true).setResizable(true));
        grid.setItems(rows);
        grid.setWidthFull();
        grid.setHeight("28em");
        Div content = new Div(new Paragraph(messages.formatMessage(QueryPanels.class, "detailRows",
                rows.size(), DETAIL_ROWS)), grid);
        content.setWidthFull();
        dialogs.createMessageDialog()
                .withHeader(message("detail"))
                .withContent(content)
                .withWidth("72em")
                .open();
    }

    private static String plain(BigDecimal value) {
        return value.stripTrailingZeros().toPlainString();
    }

    @Nullable
    private static QueryVersion previousOf(List<QueryVersion> newestFirst, QueryVersion version) {
        int index = newestFirst.indexOf(version);
        return index + 1 < newestFirst.size() ? newestFirst.get(index + 1) : null;
    }

    private String changeSummary(QueryVersion version, @Nullable QueryVersion previous) {
        if (previous == null) {
            return message("changed.first");
        }
        List<String> changed = new ArrayList<>();
        if (differs(version.getQueryText(), previous.getQueryText())) {
            changed.add(message("changed.queryText"));
        }
        if (differs(version.getFormula(), previous.getFormula())) {
            changed.add(message("changed.formula"));
        }
        if (differs(version.getDetailSql(), previous.getDetailSql())) {
            changed.add(message("changed.detailSql"));
        }
        if (differs(version.getLongDescription(), previous.getLongDescription())) {
            changed.add(message("changed.longDescription"));
        }
        return String.join(", ", changed);
    }

    private static boolean differs(@Nullable String left, @Nullable String right) {
        return !Objects.equals(StringUtils.hasText(left) ? left : null, StringUtils.hasText(right) ? right : null);
    }

    private void showVersion(QueryVersion version, @Nullable QueryVersion previous) {
        Div content = new Div();
        addText(content, "queryText", version.getQueryText(),
                previous != null && differs(version.getQueryText(), previous.getQueryText()));
        addText(content, "formula", version.getFormula(),
                previous != null && differs(version.getFormula(), previous.getFormula()));
        addText(content, "detailSql", version.getDetailSql(),
                previous != null && differs(version.getDetailSql(), previous.getDetailSql()));
        addText(content, "longDescription", version.getLongDescription(),
                previous != null && differs(version.getLongDescription(), previous.getLongDescription()));
        dialogs.createMessageDialog()
                .withHeader(messages.formatMessage(QueryPanels.class, "versionHeader", version.getVersionNo(),
                        formatter.formatLocalDate(version.getValidFrom())))
                .withContent(content)
                .withWidth("60em")
                .open();
    }

    private void addText(Div content, String captionKey, @Nullable String text, boolean changed) {
        if (StringUtils.hasText(text)) {
            String caption = message(captionKey);
            content.add(new H5(changed ? caption + " — " + message("changed.mark") : caption), new Pre(text));
        }
    }

    private static String firstLine(@Nullable String text) {
        if (text == null) {
            return "";
        }
        String line = text.strip().lines().findFirst().orElse("");
        return line.length() > 120 ? line.substring(0, 120) + "…" : line;
    }

    private String message(String key) {
        return messages.getMessage(QueryPanels.class, key);
    }
}
