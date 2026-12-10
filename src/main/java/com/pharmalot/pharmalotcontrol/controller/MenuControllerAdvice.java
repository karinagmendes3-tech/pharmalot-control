package com.pharmalot.pharmalotcontrol.controller;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

@ControllerAdvice
public class MenuControllerAdvice {
    @ModelAttribute("administrador")
    public boolean administrador(HttpServletRequest request) {
        return request.isUserInRole("ADMIN");
    }
}
