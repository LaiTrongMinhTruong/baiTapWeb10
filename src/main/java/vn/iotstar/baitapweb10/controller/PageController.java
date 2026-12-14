package vn.iotstar.baitapweb10.controller;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
public class PageController {

    @GetMapping("/")
    public String dashboard(Model model) {
        model.addAttribute("activeNav", "dashboard");
        return "dashboard";
    }

    @GetMapping("/login")
    public String login() {
        return "auth/login";
    }

    @GetMapping("/register")
    public String register() {
        return "auth/register";
    }

    @GetMapping("/verify-otp")
    public String verifyOtp(@RequestParam(required = false) String email, Model model) {
        model.addAttribute("email", email != null ? email : "");
        return "auth/verify-otp";
    }

    @GetMapping("/forgot-password")
    public String forgotPassword() {
        return "auth/forgot-password";
    }

    @GetMapping("/reset-password")
    public String resetPassword(@RequestParam(required = false) String email, Model model) {
        model.addAttribute("email", email != null ? email : "");
        return "auth/reset-password";
    }

    @GetMapping("/profile")
    public String profile(Model model) {
        model.addAttribute("activeNav", "profile");
        return "profile";
    }

    @GetMapping("/security")
    public String security(Model model) {
        model.addAttribute("activeNav", "security");
        return "security";
    }

    @GetMapping({"/admin", "/admin/users"})
    public String adminUsers(Model model) {
        model.addAttribute("activeNav", "admin-users");
        return "admin/users";
    }

    @GetMapping("/admin/tokens")
    public String adminTokens(Model model) {
        model.addAttribute("activeNav", "admin-tokens");
        return "admin/tokens";
    }

    @GetMapping("/error/401")
    public String error401() {
        return "error/401";
    }

    @GetMapping("/error/403")
    public String error403() {
        return "error/403";
    }

    @GetMapping("/error/404")
    public String error404() {
        return "error/404";
    }

    @GetMapping("/error/500")
    public String error500() {
        return "error/500";
    }
}
