package uz.kapitalbank.allocation.integration.stub;

import org.springframework.stereotype.Component;
import uz.kapitalbank.allocation.integration.CodeName;
import uz.kapitalbank.allocation.integration.OrgStructureProvider;

import java.util.List;

@Component
public class StubOrgStructureProvider implements OrgStructureProvider {

    private static final List<CodeName> DEPARTMENTS = List.of(
            new CodeName("RETAIL_DEPT", "Департамент розничного бизнеса"),
            new CodeName("PAYMENT_SYSTEMS", "Департамент платёжных систем"),
            new CodeName("CARD_BACK", "Департамент карточного бэк-офиса"),
            new CodeName("IT_DEPT", "Департамент информационных технологий"),
            new CodeName("ACCOUNTING", "Департамент бухгалтерского учёта и отчётности"),
            new CodeName("AHD", "Административно-хозяйственный департамент"));

    @Override
    public List<CodeName> departments() {
        return DEPARTMENTS;
    }
}
