package com.sgu.busticket.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "tickets")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Ticket {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "ticket_code", nullable = false, unique = true, length = 30)
    private String ticketCode;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private User user;

    @ManyToOne
    @JoinColumn(name = "trip_id", nullable = false)
    private Trip trip;

    @Column(name = "passenger_name", nullable = false, length = 100)
    private String passengerName;

    @Column(name = "passenger_phone", nullable = false, length = 15)
    private String passengerPhone;

    @Column(name = "passenger_email", length = 120)
    private String passengerEmail;

    @Column(name = "seat_number", nullable = false, length = 10)
    private String seatNumber;

    @Column(name = "total_price", nullable = false, precision = 12, scale = 2)
    private BigDecimal totalPrice;

    @Column(name = "coupon_code", length = 30)
    private String couponCode;

    @Column(name = "discount_amount", precision = 12, scale = 2)
    private BigDecimal discountAmount;

    // Trạng thái vé: PENDING_PAYMENT (Đang giữ ghế chờ thanh toán), BOOKED (Đã đặt), CHECKED_IN (Đã lên xe), CANCELLED (Đã hủy)
    @Column(nullable = false, length = 25)
    private String status = "BOOKED";

    @Column(name = "booking_time")
    private LocalDateTime bookingTime;

    @Column(name = "checked_in_by", length = 100)
    private String checkedInBy;

    // Kênh đặt: ONLINE / OFFLINE
    @Column(name = "booking_channel", length = 20)
    private String bookingChannel = "ONLINE";

    // Phương thức thanh toán: QR_BANK / VNPAY / CASH
    @Column(name = "payment_method", length = 20)
    private String paymentMethod = "QR_BANK";

    // Trạng thái thanh toán: PENDING / PAID / EXPIRED / REFUND_PENDING / REFUNDED
    @Column(name = "payment_status", length = 25)
    private String paymentStatus = "PAID";

    // Mã đơn thanh toán chung (gom nhiều ghế đặt trong 1 lần)
    @Column(name = "payment_ref", length = 50)
    private String paymentRef;

    @Column(name = "payment_expires_at")
    private LocalDateTime paymentExpiresAt;

    @Column(name = "paid_at")
    private LocalDateTime paidAt;

    @Column(name = "gateway_transaction_no", length = 64)
    private String gatewayTransactionNo;

    @Column(name = "gateway_bank_code", length = 30)
    private String gatewayBankCode;

    @Column(name = "refund_amount", precision = 12, scale = 2)
    private BigDecimal refundAmount;

    @Column(name = "cancel_reason", length = 255)
    private String cancelReason;

    @Column(name = "cancelled_at")
    private LocalDateTime cancelledAt;

    @Column(name = "refund_bank_name", length = 100)
    private String refundBankName;

    @Column(name = "refund_account_number", length = 30)
    private String refundAccountNumber;

    @Column(name = "refund_account_holder", length = 100)
    private String refundAccountHolder;

    @Column(name = "refunded_at")
    private LocalDateTime refundedAt;

    @Column(name = "refunded_by", length = 100)
    private String refundedBy;

    @Column(name = "refund_note", length = 255)
    private String refundNote;

    // Khóa chống đặt trùng ghế ở tầng DB: "tripId_seatNumber" khi vé còn hiệu lực, null khi đã hủy
    // (MySQL cho phép nhiều giá trị NULL trong unique index nên vé hủy không xung đột nhau)
    @Column(name = "seat_lock_key", unique = true, length = 50)
    private String seatLockKey;

    @PrePersist
    @PreUpdate
    private void syncSeatLockKey() {
        this.seatLockKey = (trip != null && seatNumber != null && !"CANCELLED".equalsIgnoreCase(status))
                ? trip.getId() + "_" + seatNumber
                : null;
    }
}
