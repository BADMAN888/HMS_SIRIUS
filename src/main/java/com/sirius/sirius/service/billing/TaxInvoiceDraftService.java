package com.sirius.sirius.service.billing;
import com.sirius.sirius.document.dto.*;
import com.sirius.sirius.document.model.DocumentFormat;
import com.sirius.sirius.document.service.ReportDocumentService;
import com.sirius.sirius.dto.TaxInvoiceDraftDtos.*;
import com.sirius.sirius.exception.*;
import com.sirius.sirius.security.HotelAccessService;
import com.sirius.sirius.store.entity.billing.*;
import com.sirius.sirius.store.enums.*;
import com.sirius.sirius.store.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.*;
import java.util.*;

@Service @RequiredArgsConstructor @Transactional(readOnly=true)
public class TaxInvoiceDraftService {
    private final TaxInvoiceDraftRepository drafts;
    private final FolioDocumentRepository documents;
    private final LegalEntityRepository entities;
    private final HotelAccessService access;
    private final ReportDocumentService renderer;
    private final Clock clock;
    public List<Candidate> candidates(Long hotelId) {
        requireHotel(hotelId);
        return documents.findAllByHotelIdOrderByIdDesc(hotelId).stream()
                .filter(d->"ISSUED".equals(d.getStatus()) && d.getSellerId()!=null && !drafts.existsByDocumentId(d.getId()))
                .map(d->new Candidate(d.getId(),d.getSellerName(),d.getBuyerName(),vatLines(d)))
                .filter(c->!c.lines().isEmpty()).toList();
    }
    public List<Draft> list(Long hotelId) {
        requireHotel(hotelId);
        var docs=documents.findAllByHotelIdOrderByIdDesc(hotelId);
        if(docs.isEmpty())return List.of();
        var byId=new HashMap<Long,FolioDocumentEntity>();docs.forEach(d->byId.put(d.getId(),d));
        return drafts.findAllByDocumentIdInOrderByIdDesc(byId.keySet()).stream()
                .map(d->response(d,byId.get(d.getDocumentId()))).toList();
    }
    @Transactional
    public Draft create(Request request) {
        var doc=documents.findByIdForUpdate(request.documentId()).orElseThrow(()->new NotFoundException("Виписку не знайдено"));
        requireHotel(doc.getHotelId());
        if(!"ISSUED".equals(doc.getStatus()) || doc.getSellerId()==null)throw new ConflictException("Виписка недоступна для проєкту");
        entities.findByIdForUpdate(doc.getSellerId()).orElseThrow(()->new NotFoundException("Постачальника не знайдено"));
        if(drafts.existsByDocumentId(doc.getId()) || drafts.existsBySellerIdAndEventYearAndInvoiceNumber(
                doc.getSellerId(),request.eventDate().getYear(),request.number().trim()))
            throw new ConflictException("Проєкт для виписки або номер уже існує");
        var vat=vatLines(doc);
        if(vat.isEmpty())throw new ValidationException("У виписці немає збережених рядків ПДВ");
        var codes=new HashMap<Integer,String>();
        for(var c:request.codes())if(codes.put(c.lineIndex(),c.code().trim())!=null)
            throw new ValidationException("Код рядка повторюється");
        var required=new HashSet<Integer>();vat.forEach(l->required.add(l.lineIndex()));
        if(required.size()!=vat.size())throw new ValidationException("У рядку є кілька ставок ПДВ");
        if(!codes.keySet().equals(required))throw new ValidationException("Вкажіть код для кожного рядка ПДВ");
        var draft=new TaxInvoiceDraftEntity();draft.setDocumentId(doc.getId());draft.setSellerId(doc.getSellerId());
        draft.setInvoiceNumber(request.number().trim());draft.setEventDate(request.eventDate());
        draft.setEventYear(request.eventDate().getYear());draft.setSellerVatId(request.sellerVatId());
        draft.setBuyerVatId(request.buyerVatId());draft.setCreatedAt(LocalDateTime.now(clock));draft.setCodes(codes);
        return response(drafts.save(draft),doc);
    }
    public GeneratedDocument export(Long id,DocumentFormat format){
        var d=drafts.findById(id).orElseThrow(()->new NotFoundException("Проєкт не знайдено"));
        var doc=documents.findById(d.getDocumentId()).orElseThrow(()->new NotFoundException("Виписку не знайдено"));
        requireHotel(doc.getHotelId());
        if(!"ISSUED".equals(doc.getStatus()))throw new ConflictException("Виписку анульовано");
        var rows=new ArrayList<List<String>>();
        rows.add(List.of("Постачальник",doc.getSellerName(),d.getSellerVatId(),"","",""));
        rows.add(List.of("Покупець",doc.getBuyerName(),d.getBuyerVatId()==null?"":d.getBuyerVatId(),"","",""));
        for(var l:vatLines(doc))rows.add(List.of(l.name(),d.getCodes().get(l.lineIndex()),l.quantity().toPlainString(),
                l.base().toPlainString(),l.rate().toPlainString(),l.vat().toPlainString()));
        String day=d.getEventDate().toString();
        return renderer.generate(new ReportDocumentRequest(doc.getHotelId(),doc.getSellerName(),
                "Проєкт податкової накладної "+d.getInvoiceNumber(),day,day,
                List.of("Назва","Код","Кількість","База","Ставка ПДВ","ПДВ"),rows),format);
    }
    private List<VatLine> vatLines(FolioDocumentEntity doc){
        return doc.getTaxes().stream().filter(t->t.getTaxType()==TaxType.VAT
                && t.getCalculationMethod()==TaxCalculationMethod.PERCENTAGE)
                .map(t->{var l=doc.getLines().get(t.getLineIndex());
                    return new VatLine(t.getLineIndex(),l.getName(),l.getQuantity(),t.getBaseAmount(),t.getRate(),t.getTaxAmount());})
                .toList();
    }
    private Draft response(TaxInvoiceDraftEntity d,FolioDocumentEntity doc){
        return new Draft(d.getId(),d.getDocumentId(),d.getInvoiceNumber(),d.getEventDate(),
                d.getSellerVatId(),d.getBuyerVatId(),!"ISSUED".equals(doc.getStatus()));
    }
    private void requireHotel(Long h){if(!access.canAccessHotel(h))throw new ForbiddenException("No access to hotel");}
}
