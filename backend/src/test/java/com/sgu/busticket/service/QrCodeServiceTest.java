package com.sgu.busticket.service;

import com.sgu.busticket.entity.Ticket;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class QrCodeServiceTest {

    private QrCodeService qrCodeService;

    @BeforeEach
    void setUp() {
        qrCodeService = new QrCodeService();
    }

    @Test
    void formatQrPayload_normalizesPrefixAndUppercase() {
        assertThat(qrCodeService.formatQrPayload("  sgu-ab12cd  "))
                .isEqualTo("SGU-TICKET|SGU-AB12CD");
        assertThatThrownBy(() -> qrCodeService.formatQrPayload("   "))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void generatePngBytesAndDataUrl_produceValidPngHeader() {
        byte[] png = qrCodeService.generatePngBytes("SGU-TICKET|SGU-123456", 260);
        assertThat(png.length).isGreaterThan(100);
        // PNG magic bytes: 89 50 4E 47 0D 0A 1A 0A
        assertThat(png[0]).isEqualTo((byte) 0x89);
        assertThat(png[1]).isEqualTo((byte) 0x50);
        assertThat(png[2]).isEqualTo((byte) 0x4E);
        assertThat(png[3]).isEqualTo((byte) 0x47);

        String dataUrl = qrCodeService.generateDataUrl("SGU-TICKET|SGU-123456", 260);
        assertThat(dataUrl).startsWith("data:image/png;base64,");
        byte[] decoded = Base64.getDecoder().decode(dataUrl.substring("data:image/png;base64,".length()));
        assertThat(decoded[0]).isEqualTo((byte) 0x89);
    }

    @Test
    void extractTicketCode_supportsPrefixedPlainCaseInsensitiveAndRejectsBlank() {
        assertThat(qrCodeService.extractTicketCode("SGU-TICKET|SGU-998877")).isEqualTo("SGU-998877");
        assertThat(qrCodeService.extractTicketCode("  sgu-ticket| sgu-998877  ")).isEqualTo("SGU-998877");
        assertThat(qrCodeService.extractTicketCode("  sgu-998877  ")).isEqualTo("SGU-998877");
        assertThat(qrCodeService.extractTicketCode("SGU-TICKET|   ")).isNull();
        assertThat(qrCodeService.extractTicketCode("   ")).isNull();
        assertThat(qrCodeService.extractTicketCode(null)).isNull();
    }

    @Test
    void isQrEligible_allowsPaidActiveTicketsAndRejectsPendingOrCancelled() {
        Ticket paidBooked = ticket("SGU-000001", "BOOKED", "PAID");
        Ticket paidCheckedIn = ticket("SGU-000002", "CHECKED_IN", "PAID");
        Ticket pending = ticket("SGU-000003", "PENDING_PAYMENT", "PENDING");
        Ticket cancelled = ticket("SGU-000004", "CANCELLED", "REFUND_PENDING");
        Ticket cancelledPaid = ticket("SGU-000005", "CANCELLED", "PAID");

        assertThat(qrCodeService.isQrEligible(paidBooked)).isTrue();
        assertThat(qrCodeService.qrPayloadFor(paidBooked)).isEqualTo("SGU-TICKET|SGU-000001");
        assertThat(qrCodeService.qrCodeDataUrlFor(paidBooked)).startsWith("data:image/png;base64,");

        assertThat(qrCodeService.isQrEligible(paidCheckedIn)).isTrue();
        assertThat(qrCodeService.qrPayloadFor(paidCheckedIn)).isEqualTo("SGU-TICKET|SGU-000002");

        assertThat(qrCodeService.isQrEligible(pending)).isFalse();
        assertThat(qrCodeService.qrPayloadFor(pending)).isNull();
        assertThat(qrCodeService.qrCodeDataUrlFor(pending)).isNull();

        assertThat(qrCodeService.isQrEligible(cancelled)).isFalse();
        assertThat(qrCodeService.qrPayloadFor(cancelled)).isNull();

        assertThat(qrCodeService.isQrEligible(cancelledPaid)).isFalse();
        assertThat(qrCodeService.qrCodeDataUrlFor(cancelledPaid)).isNull();
    }

    private Ticket ticket(String code, String status, String paymentStatus) {
        Ticket t = new Ticket();
        t.setTicketCode(code);
        t.setStatus(status);
        t.setPaymentStatus(paymentStatus);
        return t;
    }
}
