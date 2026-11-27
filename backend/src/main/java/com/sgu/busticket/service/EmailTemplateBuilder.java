package com.sgu.busticket.service;

import com.sgu.busticket.event.TicketEmailEvents.TicketEmailSnapshot;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/**
 * Dựng nội dung email HTML tiếng Việt thuần Java (không phụ thuộc Thymeleaf),
 * escape toàn bộ dữ liệu động chống HTML injection và hỗ trợ ảnh mã QR nhúng trực tiếp qua cid:qrCode.
 */
@Component
public class EmailTemplateBuilder {

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm - dd/MM/yyyy");

    public static String cidForIndex(int index) {
        return index == 0 ? "qrCode" : "qrCode-" + (index + 1);
    }

    public String buildBookingSubject(List<TicketEmailSnapshot> tickets) {
        if (tickets.size() == 1) {
            return "[SGU Bus Ticket] Vé điện tử #" + tickets.get(0).ticketCode() + " - " + tickets.get(0).routeLabel();
        }
        return "[SGU Bus Ticket] Xác nhận " + tickets.size() + " vé điện tử - " + tickets.get(0).routeLabel();
    }

    public String buildBookingConfirmationHtml(String paymentRef, List<TicketEmailSnapshot> tickets) {
        StringBuilder cards = new StringBuilder();
        for (int i = 0; i < tickets.size(); i++) {
            TicketEmailSnapshot t = tickets.get(i);
            String cid = cidForIndex(i);
            cards.append("""
                    <table width="100%%" cellpadding="0" cellspacing="0" style="border:1px solid #dbe4f0;border-radius:12px;margin-bottom:16px;background:#ffffff;overflow:hidden;">
                      <tr>
                        <td style="background:#0d6efd;color:#ffffff;padding:12px 16px;font-weight:bold;font-size:15px;">
                          VÉ ĐIỆN TỬ · MÃ VÉ: <span style="font-family:monospace;">%s</span>
                        </td>
                      </tr>
                      <tr>
                        <td style="padding:16px;">
                          <table width="100%%" cellpadding="4" cellspacing="0" style="font-size:14px;color:#1f2937;">
                            <tr><td style="color:#6b7280;width:38%%;">Tuyến đường:</td><td style="font-weight:bold;">%s</td></tr>
                            <tr><td style="color:#6b7280;">Giờ khởi hành:</td><td style="font-weight:bold;color:#0d6efd;">%s</td></tr>
                            <tr><td style="color:#6b7280;">Xe &amp; Biển số:</td><td>%s (%s)</td></tr>
                            <tr><td style="color:#6b7280;">Hành khách:</td><td>%s · %s</td></tr>
                            <tr><td style="color:#6b7280;">Số ghế:</td><td><strong style="background:#111827;color:#fff;padding:2px 8px;border-radius:6px;">%s</strong></td></tr>
                            <tr><td style="color:#6b7280;">Giá vé:</td><td style="font-weight:bold;color:#15803d;">%s</td></tr>
                            <tr><td style="color:#6b7280;">Thanh toán:</td><td style="font-weight:bold;color:#15803d;">Đã thanh toán</td></tr>
                          </table>
                          <div style="text-align:center;margin-top:14px;padding-top:14px;border-top:1px dashed #cbd5e1;">
                            <div style="font-size:12px;color:#6b7280;margin-bottom:8px;">Xuất trình mã QR này cho nhân viên soát vé khi lên xe</div>
                            <img src="cid:%s" alt="Mã QR vé %s" width="180" height="180" style="border:1px solid #e2e8f0;border-radius:8px;padding:6px;background:#fff;" />
                            <div style="font-family:monospace;font-size:12px;color:#334155;margin-top:6px;">%s</div>
                          </div>
                        </td>
                      </tr>
                    </table>
                    """.formatted(
                    esc(t.ticketCode()),
                    esc(t.routeLabel()),
                    esc(formatTime(t.departureTime())),
                    esc(t.busName()),
                    esc(t.licensePlate()),
                    esc(t.passengerName()),
                    esc(t.passengerPhone()),
                    esc(t.seatNumber()),
                    esc(formatMoney(t.totalPrice())),
                    cid,
                    esc(t.ticketCode()),
                    esc(QrCodeService.QR_PREFIX + t.ticketCode())
            ));
        }

        String refLine = (paymentRef != null && !paymentRef.isBlank())
                ? "<p style=\"margin:0 0 12px;font-size:13px;color:#475569;\">Mã đơn giao dịch: <strong style=\"font-family:monospace;\">" + esc(paymentRef) + "</strong></p>"
                : "";

        return wrapLayout(
                "#0d6efd",
                "Xác Nhận Đặt Vé Điện Tử Thành Công",
                "<p style=\"margin:0 0 12px;\">Xin chào <strong>" + esc(tickets.get(0).passengerName()) + "</strong>,</p>"
                        + "<p style=\"margin:0 0 12px;\">Cảm ơn bạn đã đặt vé tại <strong>SGU Bus Ticket</strong>. Dưới đây là thẻ vé điện tử kèm mã QR của bạn:</p>"
                        + refLine
                        + cards
                        + "<p style=\"margin:12px 0 0;font-size:13px;color:#475569;\">Vui lòng có mặt tại bến xe trước giờ khởi hành ít nhất 30 phút để soát vé và lên xe thuận lợi.</p>"
        );
    }

    public String buildCancellationSubject(TicketEmailSnapshot ticket) {
        return "[SGU Bus Ticket] Xác nhận hủy vé #" + ticket.ticketCode();
    }

    public String buildCancellationHtml(TicketEmailSnapshot ticket) {
        boolean hasRefund = ticket.refundAmount() != null && ticket.refundAmount().compareTo(BigDecimal.ZERO) > 0;
        String refundRows = hasRefund
                ? """
                  <tr><td style="color:#6b7280;">Số tiền dự kiến hoàn:</td><td style="font-weight:bold;color:#15803d;">%s</td></tr>
                  <tr><td style="color:#6b7280;">Tài khoản nhận hoàn:</td><td>%s</td></tr>
                  <tr><td style="color:#6b7280;">Trạng thái hoàn tiền:</td><td style="font-weight:bold;color:#b45309;">Đang chờ hoàn tiền</td></tr>
                  """.formatted(
                esc(formatMoney(ticket.refundAmount())),
                esc(ticket.refundBankSummary() != null ? ticket.refundBankSummary() : "Hoàn trực tiếp tại quầy / Chưa cung cấp")
        )
                : "<tr><td style=\"color:#6b7280;\">Số tiền hoàn trả:</td><td><strong>0 đ</strong></td></tr>";

        String body = """
                <p style="margin:0 0 12px;">Xin chào <strong>%s</strong>,</p>
                <p style="margin:0 0 14px;">Hệ thống xác nhận vé xe của bạn đã được <strong>hủy thành công</strong> và ghế đã được mở lại trên hệ thống.</p>
                <table width="100%%" cellpadding="6" cellspacing="0" style="border:1px solid #fecaca;border-radius:10px;background:#fff;font-size:14px;color:#1f2937;">
                  <tr><td style="color:#6b7280;width:40%%;">Mã vé đã hủy:</td><td style="font-family:monospace;font-weight:bold;color:#dc2626;">%s</td></tr>
                  <tr><td style="color:#6b7280;">Tuyến đường:</td><td><strong>%s</strong></td></tr>
                  <tr><td style="color:#6b7280;">Giờ khởi hành:</td><td>%s</td></tr>
                  <tr><td style="color:#6b7280;">Số ghế:</td><td><strong>%s</strong></td></tr>
                  <tr><td style="color:#6b7280;">Lý do hủy:</td><td>%s</td></tr>
                  %s
                </table>
                %s
                """.formatted(
                esc(ticket.passengerName()),
                esc(ticket.ticketCode()),
                esc(ticket.routeLabel()),
                esc(formatTime(ticket.departureTime())),
                esc(ticket.seatNumber()),
                esc(ticket.cancelReason() != null ? ticket.cancelReason() : "Khách hàng chủ động hủy vé"),
                refundRows,
                hasRefund
                        ? "<p style=\"margin:14px 0 0;font-size:13px;color:#475569;\">Bộ phận tài chính sẽ tiến hành chuyển khoản hoàn tiền vào tài khoản trên và gửi email xác nhận ngay khi hoàn tất.</p>"
                        : ""
        );
        return wrapLayout("#dc2626", "Thông Báo Hủy Vé Thành Công", body);
    }

    public String buildRefundSubject(TicketEmailSnapshot ticket) {
        return "[SGU Bus Ticket] Xác nhận đã hoàn tiền vé #" + ticket.ticketCode();
    }

    public String buildRefundConfirmedHtml(TicketEmailSnapshot ticket) {
        String noteRow = (ticket.refundNote() != null && !ticket.refundNote().isBlank())
                ? "<tr><td style=\"color:#6b7280;\">Ghi chú / Mã giao dịch:</td><td style=\"font-family:monospace;\">" + esc(ticket.refundNote()) + "</td></tr>"
                : "";
        String bankRow = (ticket.refundBankSummary() != null && !ticket.refundBankSummary().isBlank())
                ? "<tr><td style=\"color:#6b7280;\">Tài khoản nhận hoàn:</td><td>" + esc(ticket.refundBankSummary()) + "</td></tr>"
                : "";

        String body = """
                <p style="margin:0 0 12px;">Xin chào <strong>%s</strong>,</p>
                <p style="margin:0 0 14px;">Khoản tiền hoàn cho vé đã hủy của bạn đã được bộ phận vận hành <strong>xác nhận chuyển hoàn thành công</strong>.</p>
                <table width="100%%" cellpadding="6" cellspacing="0" style="border:1px solid #bbf7d0;border-radius:10px;background:#fff;font-size:14px;color:#1f2937;">
                  <tr><td style="color:#6b7280;width:40%%;">Mã vé:</td><td style="font-family:monospace;font-weight:bold;color:#0d6efd;">%s</td></tr>
                  <tr><td style="color:#6b7280;">Tuyến đường:</td><td><strong>%s</strong></td></tr>
                  <tr><td style="color:#6b7280;">Số tiền đã hoàn:</td><td style="font-weight:bold;font-size:16px;color:#15803d;">%s</td></tr>
                  <tr><td style="color:#6b7280;">Thời điểm hoàn tiền:</td><td>%s</td></tr>
                  %s
                  %s
                </table>
                <p style="margin:14px 0 0;font-size:13px;color:#475569;">Cảm ơn bạn đã sử dụng dịch vụ của SGU Bus Ticket. Rất mong được phục vụ bạn trong các chuyến đi tiếp theo!</p>
                """.formatted(
                esc(ticket.passengerName()),
                esc(ticket.ticketCode()),
                esc(ticket.routeLabel()),
                esc(formatMoney(ticket.refundAmount())),
                esc(formatTime(ticket.refundedAt())),
                bankRow,
                noteRow
        );
        return wrapLayout("#198754", "Xác Nhận Đã Hoàn Tiền Thành Công", body);
    }

    private String wrapLayout(String headerBg, String title, String contentHtml) {
        return """
                <!DOCTYPE html>
                <html lang="vi">
                <head><meta charset="UTF-8"></head>
                <body style="margin:0;padding:24px;background:#f1f5f9;font-family:Arial,Helvetica,sans-serif;color:#1f2937;">
                  <table width="100%%" cellpadding="0" cellspacing="0" style="max-width:620px;margin:0 auto;background:#ffffff;border-radius:14px;overflow:hidden;box-shadow:0 2px 10px rgba(0,0,0,0.06);">
                    <tr>
                      <td style="background:%s;color:#ffffff;padding:20px 24px;">
                        <div style="font-size:13px;letter-spacing:0.5px;opacity:0.9;">SGU BUS TICKET</div>
                        <div style="font-size:20px;font-weight:bold;margin-top:4px;">%s</div>
                      </td>
                    </tr>
                    <tr>
                      <td style="padding:24px;line-height:1.55;">
                        %s
                      </td>
                    </tr>
                    <tr>
                      <td style="background:#f8fafc;padding:14px 24px;font-size:12px;color:#64748b;text-align:center;border-top:1px solid #e2e8f0;">
                        Email này được gửi tự động từ hệ thống SGU Bus Ticket. Vui lòng không trả lời trực tiếp email này.
                      </td>
                    </tr>
                  </table>
                </body>
                </html>
                """.formatted(headerBg, esc(title), contentHtml);
    }

    private static String esc(String raw) {
        if (raw == null) {
            return "";
        }
        StringBuilder out = new StringBuilder(raw.length());
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            switch (c) {
                case '&' -> out.append("&amp;");
                case '<' -> out.append("&lt;");
                case '>' -> out.append("&gt;");
                case '"' -> out.append("&quot;");
                case '\'' -> out.append("&#39;");
                default -> out.append(c);
            }
        }
        return out.toString();
    }

    private static String formatTime(LocalDateTime time) {
        return time == null ? "—" : TIME_FMT.format(time);
    }

    private static String formatMoney(BigDecimal amount) {
        long vnd = amount == null ? 0L : amount.longValue();
        return NumberFormat.getNumberInstance(Locale.US).format(vnd) + " đ";
    }
}
