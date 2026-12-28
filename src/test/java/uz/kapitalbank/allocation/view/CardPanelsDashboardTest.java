package uz.kapitalbank.allocation.view;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.html.Paragraph;
import io.jmix.core.DataManager;
import io.jmix.core.Messages;
import io.jmix.flowui.UiComponents;
import io.jmix.superset.SupersetProperties;
import io.jmix.supersetflowui.component.SupersetDashboard;
import io.jmix.supersetflowui.component.dataconstraint.DatasetConstraint;
import io.jmix.supersetflowui.component.dataconstraint.DatasetConstraintsProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CardPanelsDashboardTest {

    static final String EMBEDDED_ID = "b6f53731-1da2-4768-b545-fff4fd2659c6";

    final UiComponents uiComponents = mock(UiComponents.class);
    final SupersetProperties supersetProperties = mock(SupersetProperties.class);
    final Messages messages = mock(Messages.class);
    final SupersetDashboard dashboard = mock(SupersetDashboard.class);

    @BeforeEach
    void setUp() {
        when(uiComponents.create(SupersetDashboard.class)).thenReturn(dashboard);
        when(messages.getMessage(any(Class.class), anyString())).thenReturn("hint");
        when(messages.formatMessage(any(Class.class), anyString(), any(Object[].class))).thenReturn("hint");
        when(supersetProperties.getUrl()).thenReturn("http://superset.test");
    }

    @Test
    void dashboardIsLimitedToCodeOfTheCardInEveryConfiguredDataset() {
        Component component = panels(card(EMBEDDED_ID, List.of(7, 8), "object_code")).objectDashboard("ATM'1");

        assertThat(component).isSameAs(dashboard);
        verify(dashboard).setEmbeddedId(EMBEDDED_ID);
        ArgumentCaptor<DatasetConstraintsProvider> provider = ArgumentCaptor.forClass(DatasetConstraintsProvider.class);
        verify(dashboard).setDatasetConstraintsProvider(provider.capture());
        assertThat(provider.getValue().getConstraints()).containsExactly(
                new DatasetConstraint(7, "object_code = 'ATM''1'"),
                new DatasetConstraint(8, "object_code = 'ATM''1'"));
    }

    @Test
    void hintIsShownUntilSupersetAndDashboardAreSetUp() {
        assertThat(panels(card(null, List.of(), "object_code")).objectDashboard("ATM1")).isInstanceOf(Paragraph.class);

        when(supersetProperties.getUrl()).thenReturn(null);
        assertThat(panels(card(EMBEDDED_ID, List.of(7), "object_code")).objectDashboard("ATM1"))
                .isInstanceOf(Paragraph.class);
    }

    @Test
    void unsafeCodeColumnDoesNotReachTheDashboard() {
        Component component = panels(card(EMBEDDED_ID, List.of(7), "object_code = '' or 1=1 --"))
                .objectDashboard("ATM1");

        assertThat(component).isInstanceOf(Paragraph.class);
    }

    private CardPanels panels(DashboardSettings.Card card) {
        return new CardPanels(mock(DataManager.class), messages, uiComponents, supersetProperties,
                new DashboardSettings(card, card));
    }

    private static DashboardSettings.Card card(String embeddedId, List<Integer> datasetIds, String codeColumn) {
        return new DashboardSettings.Card(embeddedId, datasetIds, codeColumn);
    }
}
