package uz.kapitalbank.allocation.view.objectlink;

import com.vaadin.flow.component.AbstractField;
import com.vaadin.flow.component.ClickEvent;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.BigDecimalField;
import com.vaadin.flow.data.renderer.ComponentRenderer;
import com.vaadin.flow.data.renderer.Renderer;
import io.jmix.flowui.DialogWindows;
import io.jmix.flowui.Notifications;
import io.jmix.flowui.component.combobox.JmixComboBox;
import io.jmix.flowui.component.valuepicker.EntityPicker;
import io.jmix.flowui.model.CollectionPropertyContainer;
import io.jmix.flowui.model.DataContext;
import io.jmix.flowui.view.Supply;
import org.jspecify.annotations.Nullable;
import uz.kapitalbank.allocation.entity.LinkLoad;
import uz.kapitalbank.allocation.entity.LinkOrigin;
import uz.kapitalbank.allocation.entity.LinkSide;
import uz.kapitalbank.allocation.entity.ObjectLinkMember;
import uz.kapitalbank.allocation.view.allocobject.ObjectPickerView;
import java.util.ArrayList;
import java.util.List;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.router.Route;
import io.jmix.core.TimeSource;
import io.jmix.flowui.component.combobox.EntityComboBox;
import io.jmix.flowui.component.radiobuttongroup.JmixRadioButtonGroup;
import io.jmix.flowui.component.textfield.JmixBigDecimalField;
import io.jmix.flowui.model.InstanceContainer;
import io.jmix.flowui.view.EditedEntityContainer;
import io.jmix.flowui.view.MessageBundle;
import io.jmix.flowui.view.StandardDetailView;
import io.jmix.flowui.view.Subscribe;
import io.jmix.flowui.view.Target;
import io.jmix.flowui.view.ViewComponent;
import io.jmix.flowui.view.ViewController;
import io.jmix.flowui.view.ViewDescriptor;
import org.springframework.beans.factory.annotation.Autowired;
import uz.kapitalbank.allocation.entity.AllocObject;
import uz.kapitalbank.allocation.entity.LinkLevel;
import uz.kapitalbank.allocation.entity.Metric;
import uz.kapitalbank.allocation.entity.ObjectGroup;
import uz.kapitalbank.allocation.entity.ObjectLink;
import uz.kapitalbank.allocation.entity.WeightMode;
import uz.kapitalbank.allocation.service.DonorControl;
import uz.kapitalbank.allocation.service.DonorControlService;
import uz.kapitalbank.allocation.service.LinkOverlapChecker;
import uz.kapitalbank.allocation.service.ObjectGroupHierarchy;
import uz.kapitalbank.allocation.view.FormChecks;
import uz.kapitalbank.allocation.view.main.MainView;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Objects;

@Route(value = "alloc/object-links/:id", layout = MainView.class)
@ViewController(id = "ObjectLink.detail")
@ViewDescriptor(path = "objectLink-detail-view.xml")
@EditedEntityContainer("objectLinkDc")
public class ObjectLinkDetailView extends StandardDetailView<ObjectLink> {

    private static final BigDecimal FULL = BigDecimal.valueOf(100);

    @ViewComponent
    private MessageBundle messageBundle;
    @ViewComponent
    private JmixRadioButtonGroup<LinkLevel> fromLevelField;
    @ViewComponent
    private JmixRadioButtonGroup<LinkLevel> toLevelField;
    @ViewComponent
    private EntityComboBox<AllocObject> fromObjectField;
    @ViewComponent
    private EntityComboBox<ObjectGroup> fromGroupField;
    @ViewComponent
    private EntityComboBox<AllocObject> toObjectField;
    @ViewComponent
    private EntityComboBox<ObjectGroup> toGroupField;
    @ViewComponent
    private JmixBigDecimalField weightPctField;
    @ViewComponent
    private JmixBigDecimalField weightAmountField;
    @ViewComponent
    private EntityComboBox<Metric> weightMetricField;
    @ViewComponent
    private Span shareHint;
    @ViewComponent
    private Span donorControlHint;

    @Autowired
    private DonorControlService donorControlService;
    @Autowired
    private LinkOverlapChecker linkOverlapChecker;
    @Autowired
    private ObjectGroupHierarchy objectGroupHierarchy;
    @Autowired
    private TimeSource timeSource;
    @Autowired
    private DialogWindows dialogWindows;
    @Autowired
    private Notifications notifications;

    @ViewComponent
    private DataContext dataContext;
    @ViewComponent
    private CollectionPropertyContainer<ObjectLinkMember> membersDc;
    @ViewComponent
    private VerticalLayout membersBox;
    @ViewComponent
    private Button addDonorsButton;
    @ViewComponent
    private Button addReceiversButton;
    @ViewComponent
    private Span autoLinkNotice;
    @ViewComponent
    private EntityPicker<LinkLoad> linkLoadField;
    @ViewComponent
    private JmixComboBox<LinkOrigin> originField;

    @Subscribe
    public void onInit(final InitEvent event) {
        fromLevelField.setItems(LinkLevel.class);
        toLevelField.setItems(LinkLevel.class);
    }

    @Subscribe
    public void onReady(final ReadyEvent event) {
        ObjectLink link = getEditedEntity();
        fromLevelField.setValue(link.getFromGroup() != null ? LinkLevel.GROUP : LinkLevel.OBJECT);
        toLevelField.setValue(link.getToGroup() != null ? LinkLevel.GROUP : LinkLevel.OBJECT);
        boolean auto = link.getOrigin() == LinkOrigin.AUTO;
        originField.setVisible(auto);
        linkLoadField.setVisible(auto);
        autoLinkNotice.setVisible(auto);
        if (auto) {
            autoLinkNotice.setText(messageBundle.getMessage("autoLinkNotice"));
            setReadOnly(true);
        }
        refreshFieldVisibility();
        refreshHints();
    }

    @Subscribe(id = "addDonorsButton", subject = "clickListener")
    public void onAddDonorsButtonClick(final ClickEvent<Button> event) {
        pickMembers(LinkSide.FROM, getEditedEntity().getFromGroup());
    }

    @Subscribe(id = "addReceiversButton", subject = "clickListener")
    public void onAddReceiversButtonClick(final ClickEvent<Button> event) {
        pickMembers(LinkSide.TO, getEditedEntity().getToGroup());
    }

    private void pickMembers(LinkSide side, @Nullable ObjectGroup group) {
        if (group == null) {
            notifications.show(messageBundle.getMessage("memberGroupRequired"));
            return;
        }
        dialogWindows.lookup(this, AllocObject.class)
                .withViewClass(ObjectPickerView.class)
                .withViewConfigurer(picker -> {
                    picker.limitToGroup(group);
                    picker.allowMultipleSelection();
                })
                .withSelectHandler(objects -> objects.forEach(object -> addMember(side, object)))
                .open();
    }

    private void addMember(LinkSide side, AllocObject object) {
        boolean present = membersDc.getItems().stream()
                .anyMatch(member -> member.getSide() == side && object.equals(member.getAllocObject()));
        if (present) {
            return;
        }
        ObjectLinkMember member = dataContext.create(ObjectLinkMember.class);
        member.setLink(getEditedEntity());
        member.setSide(side);
        member.setAllocObject(object);
        membersDc.getMutableItems().add(member);
    }

    private void removeMembers(LinkSide side) {
        List<ObjectLinkMember> removed = membersDc.getItems().stream()
                .filter(member -> member.getSide() == side)
                .toList();
        removed.forEach(member -> {
            membersDc.getMutableItems().remove(member);
            dataContext.remove(member);
        });
    }

    @Supply(to = "membersDataGrid.memberWeight", subject = "renderer")
    private Renderer<ObjectLinkMember> memberWeightRenderer() {
        return new ComponentRenderer<>(member -> {
            BigDecimalField field = new BigDecimalField();
            field.setWidth("8em");
            field.setVisible(member.getSide() == LinkSide.TO
                    && getEditedEntity().getWeightMode() == WeightMode.FIXED_PCT);
            field.setReadOnly(isReadOnly());
            field.setValue(member.getWeightPct());
            field.addValueChangeListener(change -> {
                member.setWeightPct(change.getValue());
                refreshHints();
            });
            return field;
        });
    }

    private List<ObjectLinkMember> members(LinkSide side) {
        return membersDc.getItems().stream().filter(member -> member.getSide() == side).toList();
    }

    @Nullable
    private BigDecimal memberWeightTotal() {
        List<ObjectLinkMember> receivers = members(LinkSide.TO);
        if (receivers.isEmpty() || receivers.stream().anyMatch(member -> member.getWeightPct() == null)) {
            return null;
        }
        return receivers.stream().map(ObjectLinkMember::getWeightPct).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    @Subscribe("fromLevelField")
    public void onFromLevelChange(
            final AbstractField.ComponentValueChangeEvent<JmixRadioButtonGroup<LinkLevel>, LinkLevel> event) {
        if (event.isFromClient()) {
            getEditedEntity().setFromObject(null);
            getEditedEntity().setFromGroup(null);
            removeMembers(LinkSide.FROM);
        }
        refreshFieldVisibility();
    }

    @Subscribe("toLevelField")
    public void onToLevelChange(
            final AbstractField.ComponentValueChangeEvent<JmixRadioButtonGroup<LinkLevel>, LinkLevel> event) {
        if (event.isFromClient()) {
            getEditedEntity().setToObject(null);
            getEditedEntity().setToGroup(null);
            removeMembers(LinkSide.TO);
        }
        refreshFieldVisibility();
    }

    @Subscribe(id = "objectLinkDc", target = Target.DATA_CONTAINER)
    public void onObjectLinkDcItemPropertyChange(final InstanceContainer.ItemPropertyChangeEvent<ObjectLink> event) {
        if ("fromGroup".equals(event.getProperty())) {
            removeMembers(LinkSide.FROM);
        }
        if ("toGroup".equals(event.getProperty())) {
            removeMembers(LinkSide.TO);
        }
        if ("weightMode".equals(event.getProperty())) {
            membersDc.getItems().forEach(member -> member.setWeightPct(null));
            membersDc.setItems(new ArrayList<>(membersDc.getItems()));
        }
        refreshFieldVisibility();
        refreshHints();
    }

    @Subscribe
    public void onValidation(final ValidationEvent event) {
        ObjectLink link = getEditedEntity();
        boolean donorSet = (link.getFromObject() == null) != (link.getFromGroup() == null);
        boolean receiverSet = (link.getToObject() == null) != (link.getToGroup() == null);
        if (!donorSet) {
            event.getErrors().add(messageBundle.getMessage("donorExactlyOne"));
        }
        if (!receiverSet) {
            event.getErrors().add(messageBundle.getMessage("receiverExactlyOne"));
        }
        boolean sameObject = link.getFromObject() != null && Objects.equals(link.getFromObject(), link.getToObject());
        boolean sameGroup = link.getFromGroup() != null && Objects.equals(link.getFromGroup(), link.getToGroup());
        if (sameObject || sameGroup) {
            event.getErrors().add(messageBundle.getMessage("donorEqualsReceiver"));
        }
        if (link.getWeightMode() == WeightMode.FIXED_PCT) {
            boolean someWeights = members(LinkSide.TO).stream().anyMatch(member -> member.getWeightPct() != null);
            BigDecimal memberTotal = memberWeightTotal();
            if (someWeights && memberTotal == null) {
                event.getErrors().add(messageBundle.getMessage("memberWeightsPartial"));
            } else if (memberTotal != null) {
                link.setWeightPct(memberTotal);
            }
            if (members(LinkSide.TO).stream().anyMatch(member -> member.getWeightPct() != null
                    && member.getWeightPct().signum() <= 0)) {
                event.getErrors().add(messageBundle.getMessage("memberWeightPositive"));
            }
        }
        if (link.getWeightMode() == WeightMode.FIXED_PCT && FormChecks.notPercent(link.getWeightPct())) {
            event.getErrors().add(messageBundle.getMessage("weightPctRequired"));
        }
        if (usesMetric(link) && link.getWeightMetric() == null) {
            event.getErrors().add(messageBundle.getMessage("weightMetricRequired"));
        }
        if (link.getWeightMode() == WeightMode.FIXED_SUM
                && (link.getWeightAmount() == null || link.getWeightAmount().signum() == 0)) {
            event.getErrors().add(messageBundle.getMessage("weightAmountRequired"));
        }
        if (FormChecks.endsBeforeStart(link.getStartDate(), link.getEndDate())) {
            event.getErrors().add(messageBundle.getMessage("endBeforeStart"));
        }
        if (donorSet && receiverSet && linkOverlapChecker.hasOverlappingDuplicate(link)) {
            event.getErrors().add(messageBundle.getMessage("overlappingDuplicate"));
        }
    }

    @Subscribe
    public void onBeforeSave(final BeforeSaveEvent event) {
        if (getEditedEntity().getWeightMode() != WeightMode.FIXED_PCT) {
            getEditedEntity().setWeightPct(null);
        }
        if (!usesMetric(getEditedEntity())) {
            getEditedEntity().setWeightMetric(null);
        }
        if (getEditedEntity().getWeightMode() != WeightMode.FIXED_SUM) {
            getEditedEntity().setWeightAmount(null);
        }
    }

    private static boolean usesMetric(ObjectLink link) {
        return link.getWeightMode() != null && link.getWeightMode().usesMetric();
    }

    private static boolean takenAsStated(ObjectLink link) {
        return link.getWeightMode() != null && link.getWeightMode().isTakenAsStated();
    }

    private void refreshFieldVisibility() {
        boolean fromGroup = fromLevelField.getValue() == LinkLevel.GROUP;
        boolean toGroup = toLevelField.getValue() == LinkLevel.GROUP;
        fromObjectField.setVisible(!fromGroup);
        fromGroupField.setVisible(fromGroup);
        toObjectField.setVisible(!toGroup);
        toGroupField.setVisible(toGroup);
        weightPctField.setVisible(getEditedEntity().getWeightMode() == WeightMode.FIXED_PCT);
        weightMetricField.setVisible(usesMetric(getEditedEntity()));
        weightAmountField.setVisible(getEditedEntity().getWeightMode() == WeightMode.FIXED_SUM);
        membersBox.setVisible(fromGroup || toGroup);
        addDonorsButton.setVisible(fromGroup);
        addReceiversButton.setVisible(toGroup);
        addDonorsButton.setEnabled(!isReadOnly());
        addReceiversButton.setEnabled(!isReadOnly());
    }

    private void refreshHints() {
        ObjectLink link = getEditedEntity();
        shareHint.setText(shareHintText(link));
        donorControlHint.setText(donorControlText(link));
    }

    private String shareHintText(ObjectLink link) {
        if (link.getToGroup() == null || link.getWeightMode() == WeightMode.NONE || link.getWeightMode() == null
                || link.getWeightMode().usesMetric() && takenAsStated(link)) {
            return "";
        }
        List<ObjectLinkMember> receivers = members(LinkSide.TO);
        if (link.getWeightMode() == WeightMode.FIXED_PCT && memberWeightTotal() != null) {
            return messageBundle.formatMessage("shareHintMembers", FormChecks.percent(memberWeightTotal()));
        }
        long objects = receivers.isEmpty()
                ? objectGroupHierarchy.countActiveObjects(link.getToGroup().getId(), controlDate(link))
                : receivers.size();
        if (objects == 0) {
            return messageBundle.getMessage("shareHintEmpty");
        }
        if (link.getWeightMode() == WeightMode.FIXED_SUM) {
            return messageBundle.formatMessage("shareHintSum", objects);
        }
        BigDecimal linkPct = link.getWeightMode() == WeightMode.FIXED_PCT && link.getWeightPct() != null
                ? link.getWeightPct() : FULL;
        BigDecimal share = linkPct.divide(BigDecimal.valueOf(objects), 3, RoundingMode.HALF_UP);
        String key = link.getWeightMode() == WeightMode.METRIC ? "shareHintMetric" : "shareHint";
        return messageBundle.formatMessage(key, objects, share.toPlainString().replace('.', ','));
    }

    private String donorControlText(ObjectLink link) {
        if (link.getFromObject() == null && link.getFromGroup() == null) {
            return "";
        }
        if (takenAsStated(link)) {
            return messageBundle.getMessage("donorAsStated");
        }
        DonorControl control = donorControlService.forLink(link, controlDate(link));
        return switch (control.status()) {
            case OK -> messageBundle.getMessage("donorOk");
            case UNDER -> messageBundle.formatMessage("donorUnder",
                    FormChecks.percent(control.totalPct()), FormChecks.percent(control.deviationPct()));
            case OVER -> messageBundle.formatMessage("donorOver", FormChecks.percent(control.totalPct()));
        };
    }

    private LocalDate controlDate(ObjectLink link) {
        LocalDate today = timeSource.now().toLocalDate();
        return link.getStartDate() != null && link.getStartDate().isAfter(today) ? link.getStartDate() : today;
    }
}
