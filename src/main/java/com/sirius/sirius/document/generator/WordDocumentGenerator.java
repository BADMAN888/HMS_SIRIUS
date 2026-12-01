package com.sirius.sirius.document.generator;

import com.deepoove.poi.XWPFTemplate;
import com.sirius.sirius.document.dto.DocumentData;
import com.sirius.sirius.document.model.DocumentFormat;
import com.sirius.sirius.document.model.DocumentType;
import com.sirius.sirius.exception.ValidationException;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.Map;

@Component
public class WordDocumentGenerator implements DocumentGenerator {
    private final ResourceLoader resourceLoader;

    public WordDocumentGenerator(ResourceLoader resourceLoader) {
        this.resourceLoader = resourceLoader;
    }

    @Override
    public DocumentFormat format() {
        return DocumentFormat.DOCX;
    }

    @Override
    public byte[] generate(DocumentType type, DocumentData data) {
        if (type != DocumentType.REGISTRATION_CARD
                && type != DocumentType.BOOKING_CONFIRMATION
                && type != DocumentType.GROUP_CONFIRMATION
                && type != DocumentType.GROUP_CANCELLATION) {
            throw new ValidationException("Unsupported Word document type: " + type);
        }
        if (type == DocumentType.GROUP_CANCELLATION) {
            return generateGroupCancellationDocx(data);
        }
        String templateName = type == DocumentType.REGISTRATION_CARD
                ? "registration-card.docx" : "booking-confirmation.docx";
        Resource resource = resourceLoader.getResource("classpath:templates/" + templateName);
        if (!resource.exists()) {
            throw new IllegalStateException("Registration card template was not found");
        }
        Map<String, Object> variables = Map.ofEntries(
                Map.entry("hotelName", valueOrBlank(data.hotelName())),
                Map.entry("hotelAddress", valueOrBlank(data.hotelAddress())),
                Map.entry("hotelPhone", valueOrBlank(data.hotelPhone())),
                Map.entry("hotelEmail", valueOrBlank(data.hotelEmail())),
                Map.entry("primaryGuestFullName", valueOrBlank(data.primaryGuestFullName())),
                Map.entry("dateOfBirth", valueOrBlank(data.dateOfBirth())),
                Map.entry("phoneNumber", valueOrBlank(data.phoneNumber())),
                Map.entry("email", valueOrBlank(data.email())),
                Map.entry("nationality", valueOrBlank(data.nationality())),
                Map.entry("address", valueOrBlank(data.address())),
                Map.entry("confirmationNumber", valueOrBlank(data.reservationNumber())),
                Map.entry("roomNumber", valueOrBlank(data.roomNumber())),
                Map.entry("checkIn", valueOrBlank(data.checkInDate())),
                Map.entry("checkInTime", valueOrBlank(data.checkInTime())),
                Map.entry("checkOut", valueOrBlank(data.checkOutDate())),
                Map.entry("checkOutTime", valueOrBlank(data.checkOutTime())),
                Map.entry("roomCategory", valueOrBlank(data.roomCategory())),
                Map.entry("rateName", valueOrBlank(data.rateName())),
                Map.entry("guestCount", valueOrBlank(data.guestCount())),
                Map.entry("reservationStatus", valueOrBlank(data.reservationStatus()))
        );
        try (InputStream input = resource.getInputStream();
             XWPFTemplate template = XWPFTemplate.compile(input).render(variables);
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            template.write(output);
            return output.toByteArray();
        } catch (Exception exception) {
            throw new IllegalStateException("Could not generate registration card", exception);
        }
    }

    private byte[] generateGroupCancellationDocx(DocumentData data) {
        try (var doc = new org.apache.poi.xwpf.usermodel.XWPFDocument();
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            var title = doc.createParagraph();
            var run = title.createRun();
            run.setBold(true);
            run.setFontSize(14);
            run.setText("ПІДТВЕРДЖЕННЯ АНУЛЮВАННЯ ГРУПИ / GROUP CANCELLATION");

            var rows = java.util.List.of(
                    Map.entry("Готель / Hotel", valueOrBlank(data.hotelName())),
                    Map.entry("Номер групи / Group Reference", valueOrBlank(data.reservationNumber())),
                    Map.entry("Статус / Status", valueOrBlank(data.reservationStatus())),
                    Map.entry("Назва групи / Group name", valueOrBlank(data.roomNumber())),
                    Map.entry("Контактна особа / Organizer", valueOrBlank(data.primaryGuestFullName())),
                    Map.entry("Телефон / Phone", valueOrBlank(data.phoneNumber())),
                    Map.entry("Email", valueOrBlank(data.email())),
                    Map.entry("Заїзд / Check-in", (valueOrBlank(data.checkInDate()) + " " + valueOrBlank(data.checkInTime())).trim()),
                    Map.entry("Виїзд / Check-out", (valueOrBlank(data.checkOutDate()) + " " + valueOrBlank(data.checkOutTime())).trim()),
                    Map.entry("Кількість номерів / Rooms", valueOrBlank(data.roomCategory())),
                    Map.entry("Кількість гостей / Guests", valueOrBlank(data.guestCount())),
                    Map.entry("Тариф / Rate plan", valueOrBlank(data.rateName()))
            );
            var table = doc.createTable(rows.size(), 2);
            for (int i = 0; i < rows.size(); i++) {
                table.getRow(i).getCell(0).setText(rows.get(i).getKey());
                table.getRow(i).getCell(1).setText(rows.get(i).getValue());
            }
            doc.write(output);
            return output.toByteArray();
        } catch (Exception exception) {
            throw new IllegalStateException("Could not generate group cancellation Word document", exception);
        }
    }

    private String valueOrBlank(String value) {
        return value == null ? "" : value;
    }
}
