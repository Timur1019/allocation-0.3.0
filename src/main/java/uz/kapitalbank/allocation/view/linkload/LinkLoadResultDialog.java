package uz.kapitalbank.allocation.view.linkload;

import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Pre;
import io.jmix.flowui.Dialogs;
import io.jmix.flowui.view.MessageBundle;
import uz.kapitalbank.allocation.service.LinkLoadResult;

import java.util.stream.Collectors;

final class LinkLoadResultDialog {

    private LinkLoadResultDialog() {
    }

    static void show(Dialogs dialogs, MessageBundle messages, String header, LinkLoadResult result) {
        String summary = messages.formatMessage("loadSummary", result.rowsTotal(), result.created(),
                result.updated(), result.closed(), result.reopened(), result.errors());
        String rows = result.preview().stream()
                .map(row -> "%-9s %-20s → %-20s%s".formatted(messages.getMessage("loadAction." + row.action()),
                        row.fromCode() == null ? "" : row.fromCode(),
                        row.toCode() == null ? "" : row.toCode(),
                        row.message() == null ? "" : "  — " + row.message()))
                .collect(Collectors.joining("\n"));
        Div content = new Div(new Paragraph(summary), new Pre(rows.isEmpty() ? messages.getMessage("noChanges") : rows));
        dialogs.createMessageDialog()
                .withHeader(header)
                .withContent(content)
                .withWidth("60em")
                .open();
    }
}
