package com.shivam.bankinginterface.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/** Serves the shared HTML page for the banking screens. */
@Controller
public class PageController {
    /** Forwards supported browser routes to the frontend. */
    @GetMapping({"/", "/login", "/dashboard", "/admin",
            "/manager", "/transactions", "/history", "/accounts",
            "/walk-in", "/branches", "/staff", "/change-password",
            "/profile"})
    public String page() {
        return "forward:/app.html";
    }
}