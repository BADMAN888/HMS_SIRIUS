package com.sirius.sirius.store.repository;
import com.sirius.sirius.store.entity.billing.JournalLineEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
public interface JournalLineRepository extends JpaRepository<JournalLineEntity, Long> {
    List<JournalLineEntity> findAllByEntryIdOrderByIdAsc(Long entryId);
    interface AccountTotals {
        Long getAccountId();
        BigDecimal getDebit();
        BigDecimal getCredit();
    }
    @Query("""
        select l.accountId as accountId, sum(l.debit) as debit, sum(l.credit) as credit
        from JournalLineEntity l, JournalEntryEntity e
        where l.entryId = e.id and e.hotelId = :hotel and e.legalEntityId = :entity
          and e.entryDate between :fromDate and :toDate
        group by l.accountId
        """)
    List<AccountTotals> totals(@Param("hotel") Long hotel, @Param("entity") Long entity,
                               @Param("fromDate") LocalDate from, @Param("toDate") LocalDate to);
}
