package uz.kapitalbank.allocation.service;

import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * Outcome of filling object links from a query.
 *
 * @param preview first rows with their actions, unchanged rows excluded
 */
public record LinkLoadResult(int rowsTotal, int created, int updated, int closed, int reopened, int errors,
                             List<PreviewRow> preview, String executedSql) {

    /**
     * Row of the load preview.
     */
    public record PreviewRow(ObjectLoadAction action, @Nullable String fromCode, @Nullable String toCode,
                             @Nullable String message) {
    }
}
