package com.sirius.sirius.dto;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
public final class TaxInvoiceDraftDtos {
    private TaxInvoiceDraftDtos(){}
    public record Code(@Min(0) int lineIndex,@NotBlank @Size(max=30) String code) {}
    public record Request(@NotNull @Positive Long documentId,@NotBlank @Size(max=30) String number,
                          @NotNull LocalDate eventDate,@NotBlank @Pattern(regexp="[0-9]{10,12}") String sellerVatId,
                          @Pattern(regexp="[0-9]{10,12}") String buyerVatId,
                          @NotEmpty @Size(max=1000) List<@Valid Code> codes) {}
    public record VatLine(int lineIndex,String name,BigDecimal quantity,BigDecimal base,BigDecimal rate,BigDecimal vat) {}
    public record Candidate(Long documentId,String sellerName,String buyerName,List<VatLine> lines) {}
    public record Draft(Long id,Long documentId,String number,LocalDate eventDate,String sellerVatId,
                        String buyerVatId,boolean documentVoided) {}
}
