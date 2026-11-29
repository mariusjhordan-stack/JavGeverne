package com.cronos.web.pages;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.boot.web.servlet.error.ErrorController;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.RequestMapping;

/** Unknown addresses get the house's 404 page; anything else that failed gets a short apology. */
@Controller
public class ErrorPages implements ErrorController {
    @RequestMapping("/error")
    public String error(HttpServletRequest request, Model model) {
        Object status = request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE);
        int code = status instanceof Integer i ? i : 500;
        if (code == 404) return "pages/not-found";
        model.addAttribute("message", code == 403 ? "This form has expired. Reload the page and try again." : "Something went wrong. Please try again.");
        return "pages/error";
    }
}
