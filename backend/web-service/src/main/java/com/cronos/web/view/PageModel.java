package com.cronos.web.view;

import com.cronos.web.gateway.ApiException;
import com.cronos.web.gateway.SessionExpiredException;
import com.cronos.web.i18n.Formats;
import com.cronos.web.i18n.Translations;
import com.cronos.web.session.Auth;
import com.cronos.web.session.Csrf;
import com.cronos.web.session.Visitor;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.servlet.support.RequestContextUtils;
import org.springframework.web.servlet.view.RedirectView;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Year;
import java.util.List;
import java.util.Set;

/**
 * What every page needs, the way the React providers gave it to every component: the texts in the visitor's
 * language ({@code t}), prices and dates ({@code fmt}), the signed-in customer, the bag count and the form token.
 */
@ControllerAdvice(basePackages = "com.cronos.web.pages")
public class PageModel {
    /** Pages whose opening image runs under a transparent navigation bar. */
    private static final Set<String> OVER_HERO = Set.of("/", "/heritage", "/craftsmanship", "/collections", "/maisons");

    private final Translations translations;
    private final boolean devAccounts;

    public PageModel(Translations translations, @Value("${cronos.show-demo-accounts:false}") boolean devAccounts) {
        this.translations = translations;
        this.devAccounts = devAccounts;
    }

    @ModelAttribute
    public void common(HttpServletRequest request, Model model) {
        String language = Visitor.language(request);
        String currency = Visitor.currency(request);
        Auth auth = Auth.of(request.getSession(false));
        String path = request.getRequestURI();
        model.addAttribute("lang", language);
        model.addAttribute("currency", currency);
        model.addAttribute("t", translations.of(language));
        model.addAttribute("fmt", new Formats(language, currency, Visitor.zone(request)));
        model.addAttribute("languages", Translations.LANGUAGES);
        model.addAttribute("currencies", Formats.CURRENCIES);
        model.addAttribute("user", auth);
        model.addAttribute("isAdmin", auth != null && auth.isAdmin());
        model.addAttribute("cartCount", Visitor.cartCount(request));
        model.addAttribute("path", path);
        model.addAttribute("here", path + (request.getQueryString() == null ? "" : "?" + request.getQueryString()));
        model.addAttribute("overHero", OVER_HERO.contains(path));
        model.addAttribute("showAdvisor", !path.startsWith("/admin") && !path.startsWith("/checkout"));
        model.addAttribute("csrf", Csrf.token(request));
        model.addAttribute("i18nJson", translations.json(language));
        model.addAttribute("year", Year.now().getValue());
        model.addAttribute("devAccounts", devAccounts);
        var flash = RequestContextUtils.getInputFlashMap(request);
        model.addAttribute("toasts", flash == null || flash.get(Toasts.KEY) == null ? List.of() : flash.get(Toasts.KEY));
    }

    /** A refused session sends the customer to sign in again, and back here afterwards. */
    @ExceptionHandler(SessionExpiredException.class)
    public RedirectView expired(HttpServletRequest request, RedirectAttributes flash) {
        flash.addFlashAttribute("sessionExpired", true);
        String back = "GET".equals(request.getMethod()) ? request.getRequestURI() + (request.getQueryString() == null ? "" : "?" + request.getQueryString()) : "/";
        return new RedirectView("/login?from=" + URLEncoder.encode(back, StandardCharsets.UTF_8), true);
    }

    /** A 404 from the API on a page means the thing asked for does not exist; anything else is a server problem. */
    @ExceptionHandler(ApiException.class)
    public ModelAndView failed(ApiException e, HttpServletRequest request, HttpServletResponse response) {
        ModelAndView view = new ModelAndView(e.notFound() ? "pages/not-found" : "pages/error");
        Model model = new org.springframework.ui.ExtendedModelMap();
        common(request, model);
        view.addAllObjects(model.asMap());
        view.addObject("message", e.messageOr("Something went wrong. Please try again."));
        response.setStatus(e.notFound() ? 404 : e.unreachable() ? 502 : 500);
        return view;
    }
}
