package uz.kapitalbank.allocation.metric;

import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * Values a formula metric is made of for a period.
 *
 * @param operandCodes codes of the metrics the formula refers to, in the order of the formula
 * @param rows         one row per object and period that has a value of at least one operand
 */
public record FormulaBreakdown(List<String> operandCodes, List<Row> rows) {

    /**
     * @param objectCode       {@code null} for a metric without objects
     * @param linkedObjectCode {@code null} unless the metric is calculated per pair of objects
     * @param operands         stored operand values by metric code; an operand without a value is absent
     * @param result           {@code null} when an operand is missing or a division by zero occurs
     */
    public record Row(@Nullable String objectCode, @Nullable String linkedObjectCode, LocalDate periodStart,
                      Map<String, BigDecimal> operands, @Nullable BigDecimal result) {
    }
}
