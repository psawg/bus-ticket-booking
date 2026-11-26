package com.sgu.busticket.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

@Entity
@Table(name = "users")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 50)
    private String username;

    @Column(nullable = false)
    private String password;

    @Column(name = "full_name", nullable = false, length = 100)
    private String fullName;

    @Column(length = 15)
    private String phone;

    @Column(length = 100)
    private String email;

    // Vai trò: ADMIN, EMPLOYEE, CUSTOMER
    @Column(nullable = false, length = 20)
    private String role = "CUSTOMER";

    // Trạng thái tài khoản: ACTIVE (Hoạt động), LOCKED (Đã khóa)
    @Column(length = 20)
    private String status = "ACTIVE";

    // --- THÔNG TIN MỞ RỘNG CHO KHÁCH HÀNG (CUSTOMER) ---
    @Column(length = 10)
    private String gender;

    @DateTimeFormat(pattern = "yyyy-MM-dd")
    @Column(name = "date_of_birth")
    private LocalDate dateOfBirth;

    @Column(length = 255)
    private String address;

    // --- THÔNG TIN CÔNG TÁC CHO NHÂN VIÊN (EMPLOYEE) ---
    @Column(name = "employee_code", length = 30)
    private String employeeCode;

    @Column(length = 20)
    private String cccd;

    @Column(length = 100)
    private String department;

    @Column(name = "working_station", length = 150)
    private String workingStation;

    // Mã định danh "sub" do Google cấp: chỉ tài khoản có mã này mới đăng nhập được bằng Google
    @Column(name = "google_id", unique = true, length = 64)
    private String googleId;

    // Constructor 7 tham số tương thích ngược
    public User(Long id, String username, String password, String fullName, String phone, String email, String role) {
        this.id = id;
        this.username = username;
        this.password = password;
        this.fullName = fullName;
        this.phone = phone;
        this.email = email;
        this.role = role;
        this.status = "ACTIVE";
    }
}