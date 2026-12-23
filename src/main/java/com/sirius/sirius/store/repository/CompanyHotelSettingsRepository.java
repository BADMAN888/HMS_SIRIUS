package com.sirius.sirius.store.repository;
import com.sirius.sirius.store.entity.billing.CompanyHotelSettings;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
public interface CompanyHotelSettingsRepository extends JpaRepository<CompanyHotelSettings, Long> {
    Optional<CompanyHotelSettings> findByCompanyIdAndHotelId(Long companyId, Long hotelId);
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select s from CompanyHotelSettings s where s.company.id = :companyId and s.hotel.id = :hotelId")
    Optional<CompanyHotelSettings> lock(@org.springframework.data.repository.query.Param("companyId") Long companyId,
                                      @org.springframework.data.repository.query.Param("hotelId") Long hotelId);
}
