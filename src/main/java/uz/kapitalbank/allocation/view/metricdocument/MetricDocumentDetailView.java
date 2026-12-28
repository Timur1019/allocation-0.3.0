package uz.kapitalbank.allocation.view.metricdocument;

import com.vaadin.flow.component.AbstractField;
import com.vaadin.flow.router.Route;
import io.jmix.core.FileRef;
import io.jmix.flowui.component.upload.FileStorageUploadField;
import io.jmix.flowui.view.DialogMode;
import io.jmix.flowui.view.EditedEntityContainer;
import io.jmix.flowui.view.MessageBundle;
import io.jmix.flowui.view.StandardDetailView;
import io.jmix.flowui.view.Subscribe;
import io.jmix.flowui.view.ViewComponent;
import io.jmix.flowui.view.ViewController;
import io.jmix.flowui.view.ViewDescriptor;
import org.springframework.util.StringUtils;
import uz.kapitalbank.allocation.entity.MetricDocument;
import uz.kapitalbank.allocation.view.FormChecks;
import uz.kapitalbank.allocation.view.main.MainView;

import java.util.Locale;
import java.util.Set;

@Route(value = "alloc/metric-documents/:id", layout = MainView.class)
@ViewController(id = "MetricDocument.detail")
@ViewDescriptor(path = "metricDocument-detail-view.xml")
@EditedEntityContainer("metricDocumentDc")
@DialogMode(width = "36em")
public class MetricDocumentDetailView extends StandardDetailView<MetricDocument> {

    private static final Set<String> ALLOWED_EXTENSIONS =
            Set.of("pdf", "docx", "xlsx", "pptx", "png", "jpg", "jpeg", "txt", "sql");

    @ViewComponent
    private MessageBundle messageBundle;

    private boolean fileReplaced;

    static boolean hasAllowedExtension(String fileName) {
        int dot = fileName.lastIndexOf('.');
        return dot >= 0 && ALLOWED_EXTENSIONS.contains(fileName.substring(dot + 1).toLowerCase(Locale.ROOT));
    }

    @Subscribe("fileField")
    public void onFileFieldValueChange(
            final AbstractField.ComponentValueChangeEvent<FileStorageUploadField, FileRef> event) {
        fileReplaced = fileReplaced || event.isFromClient();
        if (event.getValue() != null && !StringUtils.hasText(getEditedEntity().getName())) {
            getEditedEntity().setName(event.getValue().getFileName());
        }
    }

    @Subscribe
    public void onValidation(final ValidationEvent event) {
        MetricDocument document = getEditedEntity();
        if (document.getFile() == null) {
            event.getErrors().add(messageBundle.getMessage("fileRequired"));
        } else if (fileReplaced && !hasAllowedExtension(document.getFile().getFileName())) {
            event.getErrors().add(messageBundle.getMessage("fileTypeNotAllowed"));
        }
        if (FormChecks.endsBeforeStart(document.getStartDate(), document.getEndDate())) {
            event.getErrors().add(messageBundle.getMessage("endBeforeStart"));
        }
    }
}
