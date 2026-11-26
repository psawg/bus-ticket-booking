package com.sgu.busticket.config;

import org.springframework.stereotype.Component;

import java.text.Normalizer;
import java.time.LocalDateTime;
import java.util.Locale;

@Component("imgHelper")
public class ImageHelper {

    public String busImage(String busName) {
        String text = normalize(busName);
        if (text.contains("cabin") || text.contains("phong")) {
            return "/images/buses/cabin.jpg";
        }
        if (text.contains("limousine")) {
            return "/images/buses/limousine.jpg";
        }
        if (text.contains("ghe ngoi")) {
            return "/images/buses/seater.jpg";
        }
        return "/images/buses/sleeper.jpg";
    }

    // Phân loại xe dùng chung cho bộ lọc "Loại xe" (dựa trên cùng quy tắc nhận diện tên xe như busImage)
    public String busTypeCode(String busName) {
        String text = normalize(busName);
        if (text.contains("cabin") || text.contains("phong")) {
            return "CABIN";
        }
        if (text.contains("limousine")) {
            return "LIMOUSINE";
        }
        if (text.contains("ghe ngoi")) {
            return "SEATER";
        }
        return "SLEEPER";
    }

    public String busTypeLabel(String code) {
        if (code == null) return "Khác";
        switch (code.toUpperCase(Locale.ROOT)) {
            case "CABIN": return "Cabin (Phòng đôi)";
            case "LIMOUSINE": return "Limousine";
            case "SEATER": return "Ghế ngồi";
            case "SLEEPER": return "Giường nằm";
            default: return "Khác";
        }
    }

    // Khung giờ khởi hành dùng cho bộ lọc "Giờ khởi hành": EARLY_MORNING/MORNING/AFTERNOON/EVENING
    public boolean matchesTimeSlot(LocalDateTime departureTime, String slot) {
        if (departureTime == null || slot == null) return false;
        int hour = departureTime.getHour();
        switch (slot.toUpperCase(Locale.ROOT)) {
            case "EARLY_MORNING": return hour >= 0 && hour < 6;
            case "MORNING": return hour >= 6 && hour < 12;
            case "AFTERNOON": return hour >= 12 && hour < 18;
            case "EVENING": return hour >= 18 && hour < 24;
            default: return true;
        }
    }

    public String destImage(String destination) {
        String text = normalize(destination);
        if (text.contains("da lat")) return "/images/destinations/dalat.jpg";
        if (text.contains("nha trang")) return "/images/destinations/nhatrang.jpg";
        if (text.contains("sapa") || text.contains("sa pa")) return "/images/destinations/sapa.jpg";
        if (text.contains("hue")) return "/images/destinations/hue.jpg";
        if (text.contains("can tho")) return "/images/destinations/cantho.jpg";
        if (text.contains("vung tau")) return "/images/destinations/vungtau.jpg";
        if (text.contains("phan thiet") || text.contains("mui ne")) return "/images/destinations/phanthiet.jpg";
        if (text.contains("quy nhon")) return "/images/destinations/quynhon.jpg";
        return "/images/banners/hero-banner.jpg";
    }

    private String normalize(String input) {
        if (input == null) return "";
        String lower = input.trim().toLowerCase(Locale.ROOT).replace("đ", "d");
        String norm = Normalizer.normalize(lower, Normalizer.Form.NFD);
        return norm.replaceAll("\\p{InCombiningDiacriticalMarks}+", "");
    }
}