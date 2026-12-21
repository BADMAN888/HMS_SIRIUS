package com.sirius.sirius.store.repository;
import com.sirius.sirius.store.entity.billing.TaxInvoiceDraftEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;
public interface TaxInvoiceDraftRepository extends JpaRepository<TaxInvoiceDraftEntity,Long> {
    boolean existsByDocumentId(Long id);
    boolean existsBySellerIdAndEventYearAndInvoiceNumber(Long sellerId,int year,String number);
    List<TaxInvoiceDraftEntity> findAllByDocumentIdInOrderByIdDesc(Collection<Long> ids);
}
