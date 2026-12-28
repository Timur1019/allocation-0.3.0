package uz.kapitalbank.allocation.view;

import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.util.List;

/**
 * Embedded dashboards shown on the cards of an object and of an object group.
 *
 * @param object dashboard of one object, filtered by the object code
 * @param group  dashboard of one object group, filtered by the group code
 */
@ConfigurationProperties("allocation.dashboard")
public record DashboardSettings(@DefaultValue Card object, @DefaultValue Card group) {

    /**
     * @param embeddedId embedded dashboard id from the dashboard settings; the dashboard is off while it is empty
     * @param datasetIds ids of the dashboard datasets that are limited to the code of the opened card
     * @param codeColumn dataset column that holds the code
     */
    public record Card(@Nullable String embeddedId, @DefaultValue List<Integer> datasetIds,
                       @DefaultValue("code") String codeColumn) {
    }
}
