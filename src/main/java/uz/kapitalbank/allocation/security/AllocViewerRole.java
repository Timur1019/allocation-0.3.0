package uz.kapitalbank.allocation.security;

import io.jmix.security.model.EntityAttributePolicyAction;
import io.jmix.security.model.EntityPolicyAction;
import io.jmix.security.role.annotation.EntityAttributePolicy;
import io.jmix.security.role.annotation.EntityPolicy;
import io.jmix.security.role.annotation.ResourceRole;
import io.jmix.security.role.annotation.SpecificPolicy;
import io.jmix.securityflowui.role.UiMinimalPolicies;
import io.jmix.securityflowui.role.annotation.MenuPolicy;
import io.jmix.securityflowui.role.annotation.ViewPolicy;
import uz.kapitalbank.allocation.entity.AllocModel;
import uz.kapitalbank.allocation.entity.AllocObject;
import uz.kapitalbank.allocation.entity.AllocResult;
import uz.kapitalbank.allocation.entity.AllocStep;
import uz.kapitalbank.allocation.entity.AllocUnallocated;
import uz.kapitalbank.allocation.entity.CalcPeriod;
import uz.kapitalbank.allocation.entity.CalcRun;
import uz.kapitalbank.allocation.entity.CalcRunStep;
import uz.kapitalbank.allocation.entity.LinkType;
import uz.kapitalbank.allocation.entity.MetricKind;
import uz.kapitalbank.allocation.entity.ObjectKind;
import uz.kapitalbank.allocation.entity.Metric;
import uz.kapitalbank.allocation.entity.MetricGroup;
import uz.kapitalbank.allocation.entity.MetricValue;
import uz.kapitalbank.allocation.entity.MetricValueType;
import uz.kapitalbank.allocation.entity.ObjectGroup;
import uz.kapitalbank.allocation.entity.LinkLoad;
import uz.kapitalbank.allocation.entity.MetricDocument;
import uz.kapitalbank.allocation.entity.QueryVersion;
import uz.kapitalbank.allocation.entity.User;
import uz.kapitalbank.allocation.entity.ObjectLink;
import uz.kapitalbank.allocation.entity.ObjectLinkMember;

/**
 * Read-only access to all allocation settings and results.
 */
@ResourceRole(name = "Аллокация: просмотр", code = AllocViewerRole.CODE)
public interface AllocViewerRole extends UiMinimalPolicies {

    String CODE = "alloc-viewer";

    @ViewPolicy(viewIds = {"MainView", "LoginView"})
    @SpecificPolicy(resources = "ui.loginToUi")
    void login();

    @EntityPolicy(entityClass = User.class, actions = EntityPolicyAction.READ)
    @EntityAttributePolicy(entityClass = User.class, attributes = {"username", "firstName", "lastName", "active"},
            action = EntityAttributePolicyAction.VIEW)
    @EntityPolicy(entityClass = LinkType.class, actions = EntityPolicyAction.READ)
    @EntityPolicy(entityClass = ObjectKind.class, actions = EntityPolicyAction.READ)
    @EntityPolicy(entityClass = MetricKind.class, actions = EntityPolicyAction.READ)
    @EntityPolicy(entityClass = ObjectGroup.class, actions = EntityPolicyAction.READ)
    @EntityPolicy(entityClass = AllocObject.class, actions = EntityPolicyAction.READ)
    @EntityPolicy(entityClass = ObjectLink.class, actions = EntityPolicyAction.READ)
    @EntityPolicy(entityClass = ObjectLinkMember.class, actions = EntityPolicyAction.READ)
    @EntityPolicy(entityClass = LinkLoad.class, actions = EntityPolicyAction.READ)
    @EntityPolicy(entityClass = MetricDocument.class, actions = EntityPolicyAction.READ)
    @EntityPolicy(entityClass = QueryVersion.class, actions = EntityPolicyAction.READ)
    @EntityPolicy(entityClass = CalcRun.class, actions = EntityPolicyAction.READ)
    @EntityPolicy(entityClass = AllocModel.class, actions = EntityPolicyAction.READ)
    @EntityPolicy(entityClass = AllocStep.class, actions = EntityPolicyAction.READ)
    @EntityPolicy(entityClass = CalcRunStep.class, actions = EntityPolicyAction.READ)
    @EntityPolicy(entityClass = AllocResult.class, actions = EntityPolicyAction.READ)
    @EntityPolicy(entityClass = AllocUnallocated.class, actions = EntityPolicyAction.READ)
    @EntityPolicy(entityClass = CalcPeriod.class, actions = EntityPolicyAction.READ)
    @EntityPolicy(entityClass = MetricValueType.class, actions = EntityPolicyAction.READ)
    @EntityPolicy(entityClass = MetricGroup.class, actions = EntityPolicyAction.READ)
    @EntityPolicy(entityClass = Metric.class, actions = EntityPolicyAction.READ)
    @EntityPolicy(entityClass = MetricValue.class, actions = EntityPolicyAction.READ)
    @EntityAttributePolicy(entityClass = LinkType.class, attributes = "*", action = EntityAttributePolicyAction.VIEW)
    @EntityAttributePolicy(entityClass = ObjectKind.class, attributes = "*", action = EntityAttributePolicyAction.VIEW)
    @EntityAttributePolicy(entityClass = MetricKind.class, attributes = "*", action = EntityAttributePolicyAction.VIEW)
    @EntityAttributePolicy(entityClass = ObjectGroup.class, attributes = "*", action = EntityAttributePolicyAction.VIEW)
    @EntityAttributePolicy(entityClass = AllocObject.class, attributes = "*", action = EntityAttributePolicyAction.VIEW)
    @EntityAttributePolicy(entityClass = ObjectLink.class, attributes = "*", action = EntityAttributePolicyAction.VIEW)
    @EntityAttributePolicy(entityClass = ObjectLinkMember.class, attributes = "*", action = EntityAttributePolicyAction.VIEW)
    @EntityAttributePolicy(entityClass = LinkLoad.class, attributes = "*", action = EntityAttributePolicyAction.VIEW)
    @EntityAttributePolicy(entityClass = MetricDocument.class, attributes = "*", action = EntityAttributePolicyAction.VIEW)
    @EntityAttributePolicy(entityClass = QueryVersion.class, attributes = "*", action = EntityAttributePolicyAction.VIEW)
    @EntityAttributePolicy(entityClass = CalcRun.class, attributes = "*", action = EntityAttributePolicyAction.VIEW)
    @EntityAttributePolicy(entityClass = AllocModel.class, attributes = "*", action = EntityAttributePolicyAction.VIEW)
    @EntityAttributePolicy(entityClass = AllocStep.class, attributes = "*", action = EntityAttributePolicyAction.VIEW)
    @EntityAttributePolicy(entityClass = CalcRunStep.class, attributes = "*", action = EntityAttributePolicyAction.VIEW)
    @EntityAttributePolicy(entityClass = AllocResult.class, attributes = "*", action = EntityAttributePolicyAction.VIEW)
    @EntityAttributePolicy(entityClass = AllocUnallocated.class, attributes = "*", action = EntityAttributePolicyAction.VIEW)
    @EntityAttributePolicy(entityClass = CalcPeriod.class, attributes = "*", action = EntityAttributePolicyAction.VIEW)
    @EntityAttributePolicy(entityClass = MetricValueType.class, attributes = "*", action = EntityAttributePolicyAction.VIEW)
    @EntityAttributePolicy(entityClass = MetricGroup.class, attributes = "*", action = EntityAttributePolicyAction.VIEW)
    @EntityAttributePolicy(entityClass = Metric.class, attributes = "*", action = EntityAttributePolicyAction.VIEW)
    @EntityAttributePolicy(entityClass = MetricValue.class, attributes = "*", action = EntityAttributePolicyAction.VIEW)
    void allocationData();

    @ViewPolicy(viewIds = {
            "LinkType.list", "LinkType.detail",
            "ObjectKind.list", "ObjectKind.detail", "MetricKind.list", "MetricKind.detail",
            "ObjectGroup.list", "ObjectGroup.detail",
            "AllocObject.list", "AllocObject.detail",
            "ObjectLink.list", "ObjectLink.detail", "LinkLoad.list", "LinkLoad.detail", "AllocObject.picker", "MetricDocument.detail",
            "CalcRun.list", "CalcRun.detail",
            "CalcPeriod.list", "MetricValueType.list", "MetricGroup.list", "MetricGroup.detail",
            "Metric.list", "Metric.detail", "MetricValue.list",
            "AllocModel.list", "AllocModel.detail", "AllocStep.detail", "AllocResult.list", "AllocUnallocated.list"})
    @MenuPolicy(menuIds = {
            "AllocObject.list", "ObjectGroup.list", "LinkType.list", "ObjectKind.list", "MetricKind.list",
            "ObjectLink.list", "LinkLoad.list", "CalcRun.list",
            "CalcPeriod.list", "MetricValueType.list", "MetricGroup.list", "Metric.list", "MetricValue.list",
            "AllocModel.list", "AllocResult.list", "AllocUnallocated.list"})
    void allocationViews();
}
