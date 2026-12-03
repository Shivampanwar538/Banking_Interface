package com.shivam.bankinginterface.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class PageController {
    @GetMapping({"/", "/login", "/dashboard", "/admin",
            "/manager", "/transactions", "/history", "/accounts",
            "/walk-in", "/branches", "/staff", "/change-password",
            "/profile"})
    public String page() {
        return "forward:/app.html";
    }
}