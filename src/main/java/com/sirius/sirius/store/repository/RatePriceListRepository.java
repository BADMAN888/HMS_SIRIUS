package com.sirius.sirius.store.repository;

import com.sirius.sirius.store.entity.billing.RatePriceListEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;

public interface RatePriceListRepository extends JpaRepository<RatePriceListEntity, Long> {

    List<RatePriceListEntity> findAllByRateIdOrderByValidFromDesc(Long rateId);

    boolean existsByPriceListId(Long priceListId);

    @Query("""
            SELECT COUNT(rpl) > 0
            FROM RatePriceListEntity rpl
            WHERE rpl.rate.id = :rateId
              AND (rpl.validTo IS NULL OR rpl.validTo >= :validFrom)
              AND rpl.validFrom <= :validTo
            """)
    boolean existsOverlappingWithEndDate(
            @Param("rateId") Long rateId,
            @Param("validFrom") LocalDate validFrom,
            @Param("validTo") LocalDate validTo
    );

    @Query("""
            SELECT COUNT(rpl) > 0
            FROM RatePriceListEntity rpl
            WHERE rpl.rate.id = :rateId
              AND (rpl.validTo IS NULL OR rpl.validTo >= :validFrom)
            """)
    boolean existsOverlappingWithoutEndDate(
            @Param("rateId") Long rateId,
            @Param("validFrom") LocalDate validFrom
    );

    @Query("""
            SELECT rpl
            FROM RatePriceListEntity rpl
            JOIN FETCH rpl.priceList pl
            WHERE rpl.rate.id = :rateId
              AND pl.active = true
              AND rpl.validFrom <= :date
              AND (rpl.validTo IS NULL OR rpl.validTo >= :date)
            ORDER BY rpl.priority DESC, rpl.validFrom DESC, rpl.id DESC
            """)
    List<RatePriceListEntity> findApplicablePriceLists(
            @Param("rateId") Long rateId,
            @Param("date") LocalDate date
    );

    @Query("""
            SELECT rpl
            FROM RatePriceListEntity rpl
            JOIN FETCH rpl.priceList pl
            WHERE rpl.rate.id IN :rateIds
              AND pl.active = true
              AND rpl.validFrom <= :to
              AND (rpl.validTo IS NULL OR rpl.validTo >= :from)
            ORDER BY rpl.priority DESC, rpl.validFrom DESC, rpl.id DESC
            """)
    List<RatePriceListEntity> findApplicableForRatesInRange(
            @Param("rateIds") List<Long> rateIds,
            @Param("from") LocalDate from,
            @Param("to") LocalDate to
    );
}
