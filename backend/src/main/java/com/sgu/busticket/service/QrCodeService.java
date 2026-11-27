package com.sgu.busticket.service;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import com.sgu.busticket.entity.Ticket;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;

@Service
public class QrCodeService {

    public static final String QR_PREFIX = "SGU-TICKET|";
    public static final int DEFAULT_QR_SIZE = 260;

    public boolean isQrEligible(Ticket ticket) {
        if (ticket == null || ticket.getTicketCode() == null || ticket.getTicketCode().isBlank()) {
            return false;
        }
        return "PAID".equalsIgnoreCase(ticket.getPaymentStatus())
                && ("BOOKED".equalsIgnoreCase(ticket.getStatus())
                || "CHECKED_IN".equalsIgnoreCase(ticket.getStatus()));
    }

    public String formatQrPayload(String ticketCode) {
        if (ticketCode == null || ticketCode.isBlank()) {
            throw new IllegalArgumentException("Mã vé không được rỗng khi tạo mã QR!");
        }
        return QR_PREFIX + ticketCode.trim().toUpperCase(Locale.ROOT);
    }

    public String qrPayloadFor(Ticket ticket) {
        return isQrEligible(ticket) ? formatQrPayload(ticket.getTicketCode()) : null;
    }

    public String qrCodeDataUrlFor(Ticket ticket) {
        String payload = qrPayloadFor(ticket);
        if (payload == null) {
            return null;
        }
        return generateDataUrl(payload, DEFAULT_QR_SIZE);
    }

    /**
     * Trích xuất mã vé chuẩn từ chuỗi quét QR (hỗ trợ cả "SGU-TICKET|<mã vé>" lẫn mã vé thuần).
     */
    public String extractTicketCode(String rawInput) {
        if (rawInput == null) {
            return null;
        }
        String cleaned = rawInput.trim();
        if (cleaned.isEmpty()) {
            return null;
        }
        if (cleaned.toUpperCase(Locale.ROOT).startsWith(QR_PREFIX)) {
            cleaned = cleaned.substring(QR_PREFIX.length()).trim();
        }
        return cleaned.isEmpty() ? null : cleaned.toUpperCase(Locale.ROOT);
    }

    public byte[] generatePngBytes(String payload, int size) {
        if (payload == null || payload.isBlank()) {
            throw new IllegalArgumentException("Nội dung mã QR không được rỗng!");
        }
        int safeSize = Math.max(120, Math.min(size, 600));
        try {
            Map<EncodeHintType, Object> hints = new EnumMap<>(EncodeHintType.class);
            hints.put(EncodeHintType.CHARACTER_SET, StandardCharsets.UTF_8.name());
            hints.put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M);
            hints.put(EncodeHintType.MARGIN, 1);

            QRCodeWriter writer = new QRCodeWriter();
            BitMatrix matrix = writer.encode(payload, BarcodeFormat.QR_CODE, safeSize, safeSize, hints);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            MatrixToImageWriter.writeToStream(matrix, "PNG", out);
            return out.toByteArray();
        } catch (Exception ex) {
            throw new IllegalStateException("Không thể tạo hình ảnh mã QR!", ex);
        }
    }

    public String generateDataUrl(String payload, int size) {
        byte[] png = generatePngBytes(payload, size);
        return "data:image/png;base64," + Base64.getEncoder().encodeToString(png);
    }
}
