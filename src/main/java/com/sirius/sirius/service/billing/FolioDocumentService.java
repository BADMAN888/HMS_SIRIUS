package com.sirius.sirius.service.billing;

import com.sirius.sirius.document.dto.GeneratedDocument;
import com.sirius.sirius.document.dto.ReportDocumentRequest;
import com.sirius.sirius.document.model.DocumentFormat;
import com.sirius.sirius.document.service.ReportDocumentService;
import com.sirius.sirius.dto.*;
import com.sirius.sirius.exception.*;
import com.sirius.sirius.security.HotelAccessService;
import com.sirius.sirius.store.entity.billing.FolioDocumentEntity;
import com.sirius.sirius.store.repository.FolioDocumentRepository;
import com.sirius.sirius.store.repository.FolioRepository;
import com.sirius.sirius.store.repository.LegalEntityBankAccountRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class FolioDocumentService {
    private final FolioDocumentRepository documents;
    private final FolioRepository folios;
    private final LegalEntityBankAccountRepository bankAccounts;
    private final HotelAccessService hotelAccess;
    private final ReportDocumentService renderer;
    private final Clock clock;
    private final LedgerService ledger;

    public List<FolioDocumentResponse> list(Long hotelId) {
        requireHotel(hotelId);
        return documents.findAllByHotelIdOrderByIdDesc(hotelId).stream().map(this::response).toList();
    }

    @Transactional
    public FolioDocumentResponse issue(FolioDocumentRequest request) {
        var folio = folios.findByIdForUpdate(request.folioId())
                .orElseThrow(() -> new NotFoundException("Рахунок не знайдено"));
        Long hotelId = folio.getHotel().getId();
        requireHotel(hotelId);
        var seller = folio.getServiceProvider();
        if (seller == null) throw new ValidationException("У рахунку не вказано постачальника");
        if (documents.existsByFolioIdAndStatus(folio.getId(), "ISSUED"))
            throw new ConflictException("Для рахунку вже випущено документ");
        var doc = new FolioDocumentEntity();
        doc.setHotelId(hotelId);
        doc.setFolioId(folio.getId());
        doc.setSellerName(seller.getFullName());
        doc.setSellerId(seller.getId());
        doc.setSellerEdrpou(seller.getEdrpou());
        doc.setBuyerName(request.buyerName().trim());
        doc.setBuyerIdentifier(request.buyerIdentifier() == null ? null : request.buyerIdentifier().trim());
        if (request.bankAccountId() != null) {
            var bank = bankAccounts.findByIdAndLegalEntityId(request.bankAccountId(), seller.getId())
                    .orElseThrow(() -> new NotFoundException("Банківський рахунок постачальника не знайдено"));
            if (!bank.isActive()) throw new ValidationException("Банківський рахунок неактивний");
            doc.setBankDetails(bank.getIban() + " · " + bank.getBankName() + " · " + bank.getCurrency());
        }
        BigDecimal net = BigDecimal.ZERO, tax = BigDecimal.ZERO, total = BigDecimal.ZERO;
        for (var accrual : folio.getAccruals()) {
            if (!accrual.isActive()) continue;
            var line = new FolioDocumentEntity.Line();
            line.setName(accrual.getName());
            line.setServiceDate(accrual.getServiceDate());
            line.setQuantity(accrual.getQuantity());
            line.setUnitPrice(accrual.getUnitPrice());
            line.setNetAmount(accrual.getNetAmount());
            line.setTaxAmount(accrual.getTaxAmount());
            line.setAmount(accrual.getAmount());
            int lineIndex = doc.getLines().size();
            doc.getLines().add(line);
            for (var source : accrual.getTaxes()) {
                var taxLine = new FolioDocumentEntity.Tax();
                taxLine.setLineIndex(lineIndex); taxLine.setTaxName(source.getTaxName());
                taxLine.setTaxType(source.getTaxType()); taxLine.setCalculationMethod(source.getCalculationMethod());
                taxLine.setRate(source.getRate()); taxLine.setBaseAmount(source.getBaseAmount());
                taxLine.setTaxAmount(source.getTaxAmount()); doc.getTaxes().add(taxLine);
            }
            net = net.add(line.getNetAmount());
            tax = tax.add(line.getTaxAmount());
            total = total.add(line.getAmount());
        }
        if (doc.getLines().isEmpty()) throw new ValidationException("Рахунок не містить нарахувань");
        if (total.compareTo(folio.getTotalAmount()) != 0)
            throw new ConflictException("Сума нарахувань не збігається із сумою рахунку");
        doc.setNetAmount(net);
        doc.setTaxAmount(tax);
        doc.setTotalAmount(total);
        doc.setIssuedAt(LocalDateTime.now(clock));
        doc.setStatus("ISSUED");
        doc = documents.save(doc);
        ledger.postDocument(doc, true);
        return response(doc);
    }

    @Transactional
    public FolioDocumentResponse voidDocument(Long id, String reason) {
        var doc = documents.findByIdForUpdate(id).orElseThrow(() -> new NotFoundException("Документ не знайдено"));
        requireHotel(doc.getHotelId());
        if (!"ISSUED".equals(doc.getStatus())) throw new ConflictException("Документ уже анульовано");
        doc.setStatus("VOID");
        doc.setVoidReason(reason.trim());
        ledger.reverseDocument(id, reason);
        return response(documents.save(doc));
    }

    public GeneratedDocument generate(Long id, DocumentFormat format) {
        var doc = find(id);
        var rows = new ArrayList<List<String>>();
        rows.add(List.of("Постачальник", doc.getSellerName(), doc.getSellerEdrpou(), ""));
        rows.add(List.of("Покупець", doc.getBuyerName(), doc.getBuyerIdentifier() == null ? "" : doc.getBuyerIdentifier(), ""));
        if (doc.getBankDetails() != null) rows.add(List.of("Банк", doc.getBankDetails(), "", ""));
        rows.add(List.of("Статус", doc.getStatus(), doc.getVoidReason() == null ? "" : doc.getVoidReason(), ""));
        for (var line : doc.getLines()) {
            rows.add(List.of(line.getName(), line.getServiceDate().toString(), line.getQuantity().toPlainString(), line.getAmount().toPlainString()));
        }
        rows.add(List.of("Разом", "", "", doc.getTotalAmount().toPlainString()));
        rows.add(List.of("Податки", "", "", doc.getTaxAmount().toPlainString()));
        var day = doc.getIssuedAt().toLocalDate().toString();
        return renderer.generate(new ReportDocumentRequest(doc.getHotelId(), doc.getSellerName(),
                "Виписка рахунку #" + doc.getId(), day, day, List.of("Опис", "Дані", "Кількість", "Сума"), rows), format);
    }

    private FolioDocumentEntity find(Long id) {
        var doc = documents.findById(id).orElseThrow(() -> new NotFoundException("Документ не знайдено"));
        requireHotel(doc.getHotelId());
        return doc;
    }
    private void requireHotel(Long id) {
        if (!hotelAccess.canAccessHotel(id)) throw new ForbiddenException("No access to hotel");
    }
    private FolioDocumentResponse response(FolioDocumentEntity d) {
        return new FolioDocumentResponse(d.getId(), d.getHotelId(), d.getFolioId(), d.getSellerName(),
                d.getSellerEdrpou(), d.getBankDetails(), d.getBuyerName(), d.getBuyerIdentifier(), d.getIssuedAt(),
                d.getStatus(), d.getVoidReason(), d.getTotalAmount(), d.getNetAmount(), d.getTaxAmount(), ledger.isDocumentPosted(d.getId()),
                d.getLines().stream().map(l -> new FolioDocumentResponse.Line(l.getName(), l.getServiceDate(),
                        l.getQuantity(), l.getUnitPrice(), l.getNetAmount(), l.getTaxAmount(), l.getAmount())).toList());
    }
}
