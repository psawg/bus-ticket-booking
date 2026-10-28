package com.sgu.busticket.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class HomeController {

    @GetMapping("/")
    public String home() {
        return "Home"; // Trả về trang chủ bạn đã làm
    }

    // Thêm đường dẫn mới cho trang Demo GraphQL
    @GetMapping("/demo-graphql")
    public String demoGraphql() {
        return "graphql-demo";
    }
}