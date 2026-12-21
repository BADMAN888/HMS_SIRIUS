package com.sirius.sirius.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public record FolioDocumentResponse(Long id, Long hotelId, Long folioId, String sellerName, String sellerEdrpou,
                                    String bankDetails, String buyerName, String buyerIdentifier, LocalDateTime issuedAt,
                                    String status, String voidReason, BigDecimal totalAmount, BigDecimal netAmount,
                                    BigDecimal taxAmount, boolean posted, List<Line> lines) {
    public record Line(String name, LocalDate serviceDate, BigDecimal quantity, BigDecimal unitPrice,
                       BigDecimal netAmount, BigDecimal taxAmount, BigDecimal amount) {}
}
