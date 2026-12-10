package com.sirius.sirius.document.service;

import com.sirius.sirius.document.dto.ReportDocumentRequest;
import com.sirius.sirius.document.model.DocumentFormat;
import com.sirius.sirius.exception.ForbiddenException;
import com.sirius.sirius.security.HotelAccessService;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.core.io.ResourceLoader;

import javax.imageio.ImageIO;
import java.io.ByteArrayInputStream;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ReportDocumentServiceTenantAccessTest {

    private final ResourceLoader resourceLoader = mock(ResourceLoader.class);
    private final HotelAccessService hotelAccess = mock(HotelAccessService.class);
    private final ReportDocumentService service = new ReportDocumentService(resourceLoader, hotelAccess);

    @Test
    void rejectsReportWithoutHotel() {
        assertThrows(ForbiddenException.class,
                () -> service.generate(request(null), DocumentFormat.XLSX));
    }

    @Test
    void rejectsReportForForeignHotel() {
        when(hotelAccess.canAccessHotel(2L)).thenReturn(false);

        assertThrows(ForbiddenException.class,
                () -> service.generate(request(2L), DocumentFormat.XLSX));
    }

    @Test
    void generatesReportForAccessibleHotel() {
        when(hotelAccess.canAccessHotel(1L)).thenReturn(true);

        var document = service.generate(request(1L), DocumentFormat.XLSX);

        assertThat(document.content()).isNotEmpty();
    }

    @Test
    void rendersReportPreviewAsPngImage() throws Exception {
        when(hotelAccess.canAccessHotel(1L)).thenReturn(true);
        var previewService = new ReportDocumentService(new DefaultResourceLoader(), hotelAccess);

        var preview = previewService.preview(request(1L));

        assertThat(ImageIO.read(new ByteArrayInputStream(preview))).isNotNull();
    }

    private ReportDocumentRequest request(Long hotelId) {
        return new ReportDocumentRequest(
                hotelId,
                "Hotel",
                "Report",
                "2032-01-01",
                "2032-01-02",
                List.of("Column"),
                List.of(List.of("Value"))
        );
    }
}
