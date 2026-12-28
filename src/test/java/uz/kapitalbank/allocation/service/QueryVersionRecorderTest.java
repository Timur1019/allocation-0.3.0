package uz.kapitalbank.allocation.service;

import io.jmix.core.DataManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import uz.kapitalbank.allocation.entity.FillMode;
import uz.kapitalbank.allocation.entity.ObjectGroup;
import uz.kapitalbank.allocation.entity.QueryOwnerType;
import uz.kapitalbank.allocation.entity.QueryVersion;
import uz.kapitalbank.allocation.test_support.AuthenticatedAsAdmin;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ExtendWith(AuthenticatedAsAdmin.class)
@ActiveProfiles("test")
class QueryVersionRecorderTest {

    @Autowired
    DataManager dataManager;
    @Autowired
    JdbcTemplate jdbcTemplate;

    @Test
    void groupWithoutQueriesHasNoVersions() {
        ObjectGroup group = saveGroup(FillMode.MANUAL, null);

        assertThat(versions(group)).isEmpty();
    }

    @Test
    void changesOfOneDayStayInOneVersion() {
        ObjectGroup group = saveGroup(FillMode.AUTO, "select 1");
        group.setLoadSql("select 2");
        group = dataManager.save(group);
        group.setDescription("описание не создаёт версию");
        dataManager.save(group);

        List<QueryVersion> versions = versions(group);
        assertThat(versions).hasSize(1);
        assertThat(versions.getFirst().getQueryText()).isEqualTo("select 2");
        assertThat(versions.getFirst().getValidFrom()).isEqualTo(LocalDate.now());
        assertThat(versions.getFirst().getValidTo()).isNull();
    }

    @Test
    void changeOnAnotherDayStartsNewVersionAndEndsPreviousOne() {
        ObjectGroup group = saveGroup(FillMode.AUTO, "select 1");
        jdbcTemplate.update("UPDATE alloc.query_version SET valid_from = ? WHERE owner_id = ?",
                LocalDate.now().minusDays(30), group.getId());
        group.setDetailSql("select 'detail'");
        dataManager.save(group);

        List<QueryVersion> versions = versions(group);
        assertThat(versions).hasSize(2);
        assertThat(versions.getFirst().getVersionNo()).isEqualTo(2);
        assertThat(versions.getFirst().getDetailSql()).isEqualTo("select 'detail'");
        assertThat(versions.getFirst().getQueryText()).isEqualTo("select 1");
        assertThat(versions.getLast().getValidTo()).isEqualTo(LocalDate.now().minusDays(1));
    }

    @Test
    void versionsAreRemovedWithTheirOwner() {
        ObjectGroup group = saveGroup(FillMode.AUTO, "select 1");

        dataManager.remove(group);

        assertThat(versions(group)).isEmpty();
    }

    private ObjectGroup saveGroup(FillMode fillMode, String loadSql) {
        ObjectGroup group = dataManager.create(ObjectGroup.class);
        group.setGroupCode("QV_" + System.nanoTime());
        group.setGroupName("Группа с запросом");
        group.setFillMode(fillMode);
        group.setLoadSql(loadSql);
        return dataManager.save(group);
    }

    private List<QueryVersion> versions(ObjectGroup group) {
        return dataManager.load(QueryVersion.class)
                .query("select e from QueryVersion e where e.ownerType = :type and e.ownerId = :id order by e.versionNo desc")
                .parameter("type", QueryOwnerType.OBJECT_GROUP.getId())
                .parameter("id", group.getId())
                .list();
    }
}
