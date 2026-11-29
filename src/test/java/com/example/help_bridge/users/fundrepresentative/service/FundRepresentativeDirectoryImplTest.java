package com.example.help_bridge.users.fundrepresentative.service;

import com.example.help_bridge.fundraising.fund.entity.Fund;
import com.example.help_bridge.users.fundrepresentative.entity.FundRepresentative;
import com.example.help_bridge.users.fundrepresentative.exception.FundRepresentativeNotFoundException;
import jakarta.persistence.EntityManager;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
@Import(FundRepresentativeDirectoryImpl.class)
class FundRepresentativeDirectoryImplTest {

    @Autowired
    FundRepresentativeDirectoryImpl directory;
    @Autowired
    EntityManager em;

    private Fund fund(int i) {
        Fund fund = new Fund("Fund " + i, "1234567" + i, "UA00", "Addr", "Addr",
                "+380500000000", "fund" + i + "@mail.com", "https://f" + i + ".org", Map.of());
        em.persist(fund);
        return fund;
    }

    private FundRepresentative rep(String email, Fund fund) {
        FundRepresentative rep = new FundRepresentative("Ім'я", "Прізвище", email, "+380501111111", "hash", fund);
        em.persist(rep);
        return rep;
    }

    @Test
    void findByFundIds_groupsRepresentativesWithASingleQuery() {
        var funds = List.of(fund(1), fund(2), fund(3), fund(4), fund(5));
        funds.forEach(f -> { rep("a" + f.getId() + "@mail.com", f); rep("b" + f.getId() + "@mail.com", f); });
        em.flush();
        em.clear();
        Statistics stats = em.getEntityManagerFactory().unwrap(SessionFactory.class).getStatistics();
        stats.clear();

        var byFund = directory.findByFundIds(funds.stream().map(Fund::getId).toList());

        assertThat(byFund).hasSize(5);
        assertThat(byFund.values()).allSatisfy(list -> assertThat(list).hasSize(2));
        assertThat(stats.getPrepareStatementCount()).isEqualTo(1);
    }

    @Test
    void findFundIdByEmail_ignoresCaseAndReturnsEmptyForUnknown() {
        Fund fund = fund(1);
        rep("Rep@Mail.com", fund);
        em.flush();
        em.clear();

        assertThat(directory.findFundIdByEmail("rep@mail.com")).contains(fund.getId());
        assertThat(directory.findFundIdByEmail("nobody@mail.com")).isEmpty();
    }

    @Test
    void removeFromFund_deletesOnlyThatRepresentative() {
        Fund fund = fund(1);
        FundRepresentative keep = rep("keep@mail.com", fund);
        FundRepresentative gone = rep("gone@mail.com", fund);
        em.flush();
        em.clear();

        directory.removeFromFund(fund.getId(), gone.getId());
        em.flush();
        em.clear();

        assertThat(em.createQuery("select r.email from FundRepresentative r", String.class).getResultList())
                .containsExactly("keep@mail.com");
        assertThat(keep.getId()).isNotNull();
    }

    @Test
    void removeFromFund_rejectsRepresentativeOfAnotherFund() {
        Fund fund = fund(1);
        Fund other = fund(2);
        FundRepresentative foreign = rep("foreign@mail.com", other);
        em.flush();
        em.clear();

        assertThatThrownBy(() -> directory.removeFromFund(fund.getId(), foreign.getId()))
                .isInstanceOf(FundRepresentativeNotFoundException.class);
    }

    @Test
    void removeAllOfFund_deletesEveryRepresentativeOfThatFundOnly() {
        Fund fund = fund(1);
        Fund other = fund(2);
        rep("a@mail.com", fund);
        rep("b@mail.com", fund);
        rep("c@mail.com", other);
        em.flush();
        em.clear();

        directory.removeAllOfFund(fund.getId());
        em.flush();
        em.clear();

        assertThat(em.createQuery("select r.email from FundRepresentative r", String.class).getResultList())
                .containsExactly("c@mail.com");
    }
}
