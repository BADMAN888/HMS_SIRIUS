package com.sirius.sirius.service.hotel;

import com.sirius.sirius.dto.HotelDocumentTemplateRequest;
import com.sirius.sirius.dto.HotelDocumentTemplateResponse;
import com.sirius.sirius.exception.ForbiddenException;
import com.sirius.sirius.exception.NotFoundException;
import com.sirius.sirius.exception.ValidationException;
import com.sirius.sirius.security.HotelAccessService;
import com.sirius.sirius.store.entity.hotel.HotelDocumentTemplateEntity;
import com.sirius.sirius.store.entity.hotel.HotelEntity;
import com.sirius.sirius.store.repository.HotelDocumentTemplateRepository;
import com.sirius.sirius.store.repository.HotelRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional
public class HotelDocumentTemplateService {

    public static final String KEY_BOOKING_CONFIRMATION = "BOOKING_CONFIRMATION";
    public static final String KEY_REGISTRATION_CARD = "REGISTRATION_CARD";
    public static final String KEY_INVOICE_FOLIO = "INVOICE_FOLIO";

    private static final List<String> SUPPORTED_KEYS = List.of(
            KEY_BOOKING_CONFIRMATION,
            KEY_REGISTRATION_CARD,
            KEY_INVOICE_FOLIO
    );

    private final HotelDocumentTemplateRepository templateRepository;
    private final HotelRepository hotelRepository;
    private final HotelAccessService hotelAccess;

    @Transactional(readOnly = true)
    public List<HotelDocumentTemplateResponse> getAllByHotel(Long hotelId) {
        requireHotelManageAccess(hotelId);
        HotelEntity hotel = findHotel(hotelId);

        Map<String, HotelDocumentTemplateEntity> saved = templateRepository
                .findAllByHotelIdOrderByTemplateKeyAsc(hotelId)
                .stream()
                .collect(Collectors.toMap(HotelDocumentTemplateEntity::getTemplateKey, Function.identity()));

        return SUPPORTED_KEYS.stream()
                .map(key -> {
                    HotelDocumentTemplateEntity entity = saved.get(key);
                    return entity != null ? toResponse(entity, true) : defaultResponse(hotel, key);
                })
                .toList();
    }

    public HotelDocumentTemplateResponse upsert(
            Long hotelId,
            String templateKey,
            HotelDocumentTemplateRequest request
    ) {
        requireHotelManageAccess(hotelId);
        String key = normalizeAndValidateKey(templateKey);
        HotelEntity hotel = findHotel(hotelId);

        HotelDocumentTemplateEntity entity = templateRepository
                .findByHotelIdAndTemplateKey(hotelId, key)
                .orElseGet(() -> HotelDocumentTemplateEntity.builder()
                        .hotel(hotel)
                        .templateKey(key)
                        .build());

        entity.setTitle(request.title().trim());
        entity.setSubject(request.subject() == null ? null : request.subject().trim());
        entity.setHeaderText(request.headerText());
        entity.setBodyText(request.bodyText());
        entity.setFooterText(request.footerText());
        entity.setUpdatedAt(LocalDateTime.now());

        return toResponse(templateRepository.save(entity), true);
    }

    public HotelDocumentTemplateResponse resetToDefault(Long hotelId, String templateKey) {
        requireHotelManageAccess(hotelId);
        String key = normalizeAndValidateKey(templateKey);
        HotelEntity hotel = findHotel(hotelId);

        templateRepository.findByHotelIdAndTemplateKey(hotelId, key)
                .ifPresent(templateRepository::delete);

        return defaultResponse(hotel, key);
    }

    private String normalizeAndValidateKey(String templateKey) {
        if (templateKey == null || templateKey.isBlank()) {
            throw new ValidationException("Ключ шаблону обов’язковий");
        }
        String normalized = templateKey.trim().toUpperCase();
        if (!SUPPORTED_KEYS.contains(normalized)) {
            throw new ValidationException("Невідомий ключ шаблону: " + templateKey);
        }
        return normalized;
    }

    private HotelEntity findHotel(Long hotelId) {
        return hotelRepository.findById(hotelId)
                .orElseThrow(() -> new NotFoundException("Готель не знайдено: " + hotelId));
    }

    private void requireHotelManageAccess(Long hotelId) {
        if (!hotelAccess.canManageHotelSettings(hotelId)) {
            throw new ForbiddenException("Немає прав на керування шаблонами готелю");
        }
    }

    private HotelDocumentTemplateResponse toResponse(HotelDocumentTemplateEntity entity, boolean customized) {
        return new HotelDocumentTemplateResponse(
                entity.getId(),
                entity.getHotel().getId(),
                entity.getTemplateKey(),
                entity.getTitle(),
                entity.getSubject(),
                entity.getHeaderText(),
                entity.getBodyText(),
                entity.getFooterText(),
                customized,
                entity.getUpdatedAt()
        );
    }

    private HotelDocumentTemplateResponse defaultResponse(HotelEntity hotel, String key) {
        return switch (key) {
            case KEY_BOOKING_CONFIRMATION -> new HotelDocumentTemplateResponse(
                    null,
                    hotel.getId(),
                    key,
                    "Підтвердження бронювання",
                    "Підтвердження бронювання №{{reservationId}} — {{hotelName}}",
                    "{{hotelName}} · {{hotelAddress}} · Тел: {{hotelPhone}}",
                    "Шановний(а) {{guestName}}!\n\nВаше бронювання підтверджено.\nНомер: {{roomNumber}} ({{categoryName}})\nЗаїзд: {{checkIn}} · Виїзд: {{checkOut}}\nДо сплати: {{totalAmount}} {{currency}}",
                    "Чекаємо на вас! Умови безкоштовного скасування уточнюйте на рецепції.",
                    false,
                    null
            );
            case KEY_REGISTRATION_CARD -> new HotelDocumentTemplateResponse(
                    null,
                    hotel.getId(),
                    key,
                    "Реєстраційна картка гостя",
                    "Реєстраційна картка №{{reservationId}}",
                    "{{hotelName}} · {{hotelAddress}}",
                    "Гість: {{guestName}}\nДокумент: {{documentNumber}}\nДата заїзду: {{checkIn}} · Дата виїзду: {{checkOut}}\nНомер: {{roomNumber}} · Тариф: {{rateName}}",
                    "Підписом підтверджую згоду з правилами проживання у готелі {{hotelName}}.",
                    false,
                    null
            );
            case KEY_INVOICE_FOLIO -> new HotelDocumentTemplateResponse(
                    null,
                    hotel.getId(),
                    key,
                    "Рахунок / Фоліо гостя",
                    "Рахунок по фоліо №{{folioId}}",
                    "{{legalEntityName}} · ЄДРПОУ: {{edrpou}}\nГотель: {{hotelName}}",
                    "Платник: {{guestName}}\nПеріод проживання: {{checkIn}} — {{checkOut}}\nНараховано: {{chargesTotal}} {{currency}}\nСплачено: {{paidTotal}} {{currency}}\nЗалишок: {{balance}} {{currency}}",
                    "Дякуємо, що обрали {{hotelName}}!",
                    false,
                    null
            );
            default -> throw new ValidationException("Невідомий ключ шаблону: " + key);
        };
    }
}
