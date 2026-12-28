package uz.kapitalbank.allocation.view.metricdocument;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

class MetricDocumentFileTypeTest {

    @ParameterizedTest
    @CsvSource({"Методика.PDF, true", "расчёт.xlsx, true", "query.sql, true", "scan.jpeg, true",
            "setup.exe, false", "docs.zip, false", "report.pdf.exe, false", "README, false"})
    void onlyDocumentsImagesAndTextAreAllowed(String fileName, boolean allowed) {
        assertThat(MetricDocumentDetailView.hasAllowedExtension(fileName)).isEqualTo(allowed);
    }
}
