package com.sgu.busticket.controller;

import com.sgu.busticket.config.ImageHelper;
import com.sgu.busticket.entity.Ticket;
import com.sgu.busticket.entity.Trip;
import com.sgu.busticket.entity.User;
import com.sgu.busticket.service.TicketService;
import com.sgu.busticket.service.TripService;
import com.sgu.busticket.service.VnPayService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Controller
public class BookingController {

    private final TripService tripService;
    private final TicketService ticketService;
    private final VnPayService vnPayService;
    private final ImageHelper imageHelper;

    public BookingController(TripService tripService,
                             TicketService ticketService,
                             VnPayService vnPayService,
                             ImageHelper imageHelper) {
        this.tripService = tripService;
        this.ticketService = ticketService;
        this.vnPayService = vnPayService;
        this.imageHelper = imageHelper;
    }

    @GetMapping("/booking/{tripId}")
    public String showSeatSelection(@PathVariable Long tripId, Model model) {
        Trip trip = tripService.getTripById(tripId);
        if (trip == null) {
            return "redirect:/";
        }

        int seatCount = (trip.getBus() != null && trip.getBus().getSeatCount() != null)
                ? trip.getBus().getSeatCount()
                : 40;

        Map<String, List<String>> seatLayout = ticketService.generateSeatLayout(seatCount);
        Set<String> bookedSeats = ticketService.getBookedSeatNumbers(tripId);
        String busName = (trip.getBus() != null) ? trip.getBus().getBusName() : "";

        model.addAttribute("trip", trip);
        model.addAttribute("rowA", seatLayout.get("rowA"));
        model.addAttribute("rowB", seatLayout.get("rowB"));
        model.addAttribute("bookedSeats", bookedSeats);
        model.addAttribute("availableCount", Math.max(0, seatCount - bookedSeats.size()));
        model.addAttribute("busImage", imageHelper.busImage(busName));
        return "booking/seat-selection";
    }

    // Tạo đơn giữ ghế 10 phút -> chuyển sang trang thanh toán
    @PostMapping("/booking/{tripId}")
    public String processBooking(@PathVariable Long tripId,
                                 @RequestParam String passengerName,
                                 @RequestParam String passengerPhone,
                                 @RequestParam(required = false) String passengerEmail,
                                 @RequestParam(required = false) List<String> selectedSeats,
                                 HttpSession session,
                                 RedirectAttributes redirectAttributes) {
        Trip trip = tripService.getTripById(tripId);
        if (trip == null) {
            return "redirect:/";
        }

        User currentUser = (User) session.getAttribute("currentUser");
        String email = (passengerEmail != null && !passengerEmail.isBlank())
                ? passengerEmail.trim()
                : (currentUser != null ? currentUser.getEmail() : null);

        try {
            List<Ticket> pendingTickets = ticketService.bookSeatsOnline(
                    trip, currentUser, passengerName, passengerPhone, email, selectedSeats);
            String paymentRef = pendingTickets.get(0).getPaymentRef();
            return "redirect:/booking/payment/" + paymentRef;
        } catch (IllegalArgumentException | IllegalStateException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return "redirect:/booking/" + tripId;
        }
    }

    // Màn hình chờ thanh toán với đồng hồ đếm ngược 10 phút
    @GetMapping("/booking/payment/{paymentRef}")
    public String showPaymentPage(@PathVariable String paymentRef,
                                  Model model,
                                  RedirectAttributes redirectAttributes) {
        List<Ticket> tickets = ticketService.getTicketsByPaymentRef(paymentRef);
        if (tickets.isEmpty()) {
            redirectAttributes.addFlashAttribute("errorMessage", "Không tìm thấy đơn thanh toán!");
            return "redirect:/";
        }

        Ticket first = tickets.get(0);
        if ("BOOKED".equalsIgnoreCase(first.getStatus())) {
            redirectAttributes.addFlashAttribute("successMessage", "Đơn hàng " + paymentRef + " đã được thanh toán!");
            return "redirect:/my-tickets";
        }
        if ("CANCELLED".equalsIgnoreCase(first.getStatus())) {
            redirectAttributes.addFlashAttribute("errorMessage", "Đơn hàng " + paymentRef + " đã bị hủy hoặc hết thời gian giữ ghế!");
            return "redirect:/booking/" + first.getTrip().getId();
        }

        long remainingSeconds = 0;
        if (first.getPaymentExpiresAt() != null) {
            remainingSeconds = Math.max(0, Duration.between(LocalDateTime.now(), first.getPaymentExpiresAt()).getSeconds());
        }
        if (remainingSeconds == 0) {
            ticketService.cancelPendingPayment(paymentRef);
            redirectAttributes.addFlashAttribute("errorMessage", "Đã hết 10 phút giữ ghế. Vui lòng chọn ghế lại!");
            return "redirect:/booking/" + first.getTrip().getId();
        }

        BigDecimal totalAmount = tickets.stream()
                .map(Ticket::getTotalPrice)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        String seatList = tickets.stream().map(Ticket::getSeatNumber).collect(Collectors.joining(", "));

        model.addAttribute("paymentRef", paymentRef);
        model.addAttribute("tickets", tickets);
        model.addAttribute("firstTicket", first);
        model.addAttribute("trip", first.getTrip());
        model.addAttribute("seatList", seatList);
        model.addAttribute("totalAmount", totalAmount);
        model.addAttribute("remainingSeconds", remainingSeconds);
        return "booking/payment";
    }

    // Chuyển hướng sang Cổng thanh toán VNPay kèm chữ ký HMAC-SHA512
    @PostMapping("/booking/payment/{paymentRef}/vnpay-init")
    public String initiateVnPayPayment(@PathVariable String paymentRef,
                                       HttpServletRequest request,
                                       RedirectAttributes redirectAttributes) {
        List<Ticket> tickets = ticketService.getTicketsByPaymentRef(paymentRef);
        if (tickets.isEmpty()) {
            redirectAttributes.addFlashAttribute("errorMessage", "Không tìm thấy đơn thanh toán!");
            return "redirect:/";
        }

        Ticket first = tickets.get(0);
        if (!"PENDING_PAYMENT".equalsIgnoreCase(first.getStatus())) {
            redirectAttributes.addFlashAttribute("errorMessage", "Đơn hàng này không còn ở trạng thái chờ thanh toán!");
            return "redirect:/my-tickets";
        }
        if (first.getPaymentExpiresAt() != null && LocalDateTime.now().isAfter(first.getPaymentExpiresAt())) {
            ticketService.cancelPendingPayment(paymentRef);
            redirectAttributes.addFlashAttribute("errorMessage", "Đã hết 10 phút giữ ghế. Vui lòng chọn lại ghế!");
            return "redirect:/booking/" + first.getTrip().getId();
        }

        BigDecimal totalAmount = tickets.stream()
                .map(Ticket::getTotalPrice)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        String orderInfo = "Thanh toan ve xe SGU Bus - Ma don " + paymentRef;
        String paymentUrl = vnPayService.buildPaymentUrl(
                paymentRef, totalAmount.longValue(), orderInfo, request.getRemoteAddr());
        return "redirect:" + paymentUrl;
    }

    // Callback tự động từ Cổng VNPay trả về -> Xác minh chữ ký & tự động kích hoạt vé
    @GetMapping("/booking/payment/vnpay-return")
    public String handleVnPayReturn(@RequestParam Map<String, String> params,
                                    RedirectAttributes redirectAttributes) {
        String paymentRef = params.get("vnp_TxnRef");

        if (!vnPayService.verifySignature(params)) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    "Cảnh báo bảo mật: Chữ ký giao dịch (vnp_SecureHash) không hợp lệ! Giao dịch bị từ chối.");
            return (paymentRef != null && !paymentRef.isBlank())
                    ? "redirect:/booking/payment/" + paymentRef : "redirect:/";
        }

        String responseCode = params.get("vnp_ResponseCode");
        if (!"00".equals(responseCode)) {
            String reason = "51".equals(responseCode)
                    ? "Thanh toán thất bại (Mã 51): Tài khoản không đủ số dư. Bạn vẫn còn thời gian giữ ghế để thử lại."
                    : "Giao dịch đã bị hủy trên cổng thanh toán (Mã " + responseCode + ").";
            redirectAttributes.addFlashAttribute("errorMessage", reason);
            return "redirect:/booking/payment/" + paymentRef;
        }

        List<Ticket> tickets = ticketService.getTicketsByPaymentRef(paymentRef);
        long expectedVnpAmount = tickets.stream()
                .map(Ticket::getTotalPrice)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .longValue() * 100;
        long returnedVnpAmount = Long.parseLong(params.getOrDefault("vnp_Amount", "0"));

        if (expectedVnpAmount != returnedVnpAmount) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    "Cảnh báo bảo mật: Số tiền thanh toán không khớp với đơn hàng!");
            return "redirect:/booking/payment/" + paymentRef;
        }

        try {
            List<Ticket> paidTickets = ticketService.confirmOnlinePayment(paymentRef, "VNPAY");
            String codes = paidTickets.stream().map(Ticket::getTicketCode).collect(Collectors.joining(", "));
            redirectAttributes.addFlashAttribute("successMessage",
                    "Thanh toán tự động VNPay thành công (" + paidTickets.size() + " vé: " + codes + ")! Mã giao dịch: " + params.get("vnp_TransactionNo"));
            return "redirect:/my-tickets";
        } catch (IllegalArgumentException | IllegalStateException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return "redirect:/my-tickets";
        }
    }

    // Hủy giao dịch đang chờ thanh toán để nhả ghế ngay
    @PostMapping("/booking/payment/{paymentRef}/cancel")
    public String cancelPendingPayment(@PathVariable String paymentRef,
                                       RedirectAttributes redirectAttributes) {
        List<Ticket> tickets = ticketService.getTicketsByPaymentRef(paymentRef);
        Long tripId = (!tickets.isEmpty() && tickets.get(0).getTrip() != null) ? tickets.get(0).getTrip().getId() : null;
        ticketService.cancelPendingPayment(paymentRef);
        redirectAttributes.addFlashAttribute("errorMessage", "Bạn đã hủy giao dịch thanh toán. Ghế đã được mở lại.");
        return tripId != null ? "redirect:/booking/" + tripId : "redirect:/";
    }

    @GetMapping("/my-tickets")
    public String viewMyTickets(HttpSession session, Model model) {
        User currentUser = (User) session.getAttribute("currentUser");
        if (currentUser == null) {
            return "redirect:/login?required=true";
        }

        List<Ticket> myTickets = ticketService.getTicketsByUserId(currentUser.getId());
        model.addAttribute("tickets", myTickets);
        return "booking/my-tickets";
    }

    @PostMapping("/my-tickets/cancel/{id}")
    public String cancelMyTicket(@PathVariable Long id,
                                 HttpSession session,
                                 RedirectAttributes redirectAttributes) {
        User currentUser = (User) session.getAttribute("currentUser");
        if (currentUser == null) {
            return "redirect:/login?required=true";
        }

        boolean cancelled = ticketService.cancelTicketByCustomer(id, currentUser.getId());
        if (cancelled) {
            redirectAttributes.addFlashAttribute("successMessage", "Đã hủy vé thành công. Ghế đã được mở lại trên hệ thống.");
        } else {
            redirectAttributes.addFlashAttribute("errorMessage", "Không thể hủy vé này (vé đã được check-in hoặc không hợp lệ).");
        }
        return "redirect:/my-tickets";
    }
}