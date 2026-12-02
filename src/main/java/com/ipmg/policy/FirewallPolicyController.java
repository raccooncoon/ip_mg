package com.ipmg.policy;

import com.ipmg.common.DuplicateException;
import com.ipmg.common.InvalidIpException;
import com.ipmg.common.IpRange;
import jakarta.validation.Valid;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.NoSuchElementException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/policies")
public class FirewallPolicyController {
    private static final String NOT_FOUND = "정책을 찾을 수 없습니다";
    private static final String ANY_CIDR = "0.0.0.0/0";

    private final FirewallPolicyService service;

    public FirewallPolicyController(FirewallPolicyService service) { this.service = service; }

    @GetMapping
    public String list(@RequestParam(name = "q", defaultValue = "") String q, Model model) {
        String text = q.trim().toLowerCase(Locale.ROOT);
        List<FirewallPolicy> policies = service.findAll().stream()
                .filter(p -> text.isEmpty() || matches(p, text))
                .toList();
        model.addAttribute("policies", policies);
        model.addAttribute("q", q.trim());
        return "policies/list";
    }

    @GetMapping("/new")
    public String newForm(Model model) {
        return form(model, new FirewallPolicyForm(null, "", "", Protocol.TCP, null, PolicyAction.ALLOW, null), null);
    }

    @PostMapping
    public String create(@Valid @ModelAttribute("form") FirewallPolicyForm form, BindingResult result,
                         Model model, RedirectAttributes redirect) {
        if (!result.hasErrors() && validate(form, result)) {
            try {
                service.create(form);
                redirect.addFlashAttribute("message", "저장했습니다");
                return "redirect:/policies";
            } catch (DuplicateException e) {
                result.reject("policy.duplicate", e.getMessage());
            }
        }
        return form(model, form, null);
    }

    @GetMapping("/{id}/edit")
    public String editForm(@PathVariable Long id, Model model, RedirectAttributes redirect) {
        return service.findById(id)
                .map(p -> form(model, displayAny(FirewallPolicyForm.from(p)), id))
                .orElseGet(() -> notFound(redirect));
    }

    @PostMapping("/{id}")
    public String update(@PathVariable Long id, @Valid @ModelAttribute("form") FirewallPolicyForm form,
                         BindingResult result, Model model, RedirectAttributes redirect) {
        if (service.findById(id).isEmpty()) return notFound(redirect);
        if (!result.hasErrors() && validate(form, result)) {
            try {
                service.update(id, form);
                redirect.addFlashAttribute("message", "저장했습니다");
                return "redirect:/policies";
            } catch (DuplicateException e) {
                result.reject("policy.duplicate", e.getMessage());
            } catch (NoSuchElementException e) {
                return notFound(redirect);
            }
        }
        return form(model, form, id);
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable Long id, RedirectAttributes redirect) {
        if (service.findById(id).isEmpty()) return notFound(redirect);
        service.delete(id);
        redirect.addFlashAttribute("message", "삭제했습니다");
        return "redirect:/policies";
    }

    /** 출발지·목적지·포트를 필드별로 검사해 오류를 해당 입력 칸에 붙인다. 모두 통과하면 true. */
    private static boolean validate(FirewallPolicyForm form, BindingResult result) {
        rejectIfInvalidIp("source", form.source(), result);
        rejectIfInvalidIp("destination", form.destination(), result);
        try {
            FirewallPolicyService.normalizePorts(form.ports());
        } catch (IllegalArgumentException e) {
            result.rejectValue("ports", "ports.invalid", e.getMessage());
        }
        return !result.hasErrors();
    }

    private static void rejectIfInvalidIp(String field, String value, BindingResult result) {
        try {
            IpRange.parse(value);
        } catch (InvalidIpException e) {
            result.rejectValue(field, field + ".invalid", e.getMessage());
        }
    }

    /** 새 객체를 모델에 넣으면 BindingResult 오류가 사라지므로, 표기 변환은 수정 화면 첫 진입에서만 한다. */
    private String form(Model model, FirewallPolicyForm form, Long id) {
        model.addAttribute("form", form);
        model.addAttribute("id", id);
        model.addAttribute("protocols", Protocol.values());
        model.addAttribute("actions", PolicyAction.values());
        return "policies/form";
    }

    private static FirewallPolicyForm displayAny(FirewallPolicyForm f) {
        return new FirewallPolicyForm(f.name(), anyLabel(f.source()), anyLabel(f.destination()), f.protocol(),
                f.ports(), f.action(), f.description());
    }

    private static String notFound(RedirectAttributes redirect) {
        redirect.addFlashAttribute("error", NOT_FOUND);
        return "redirect:/policies";
    }

    private static String anyLabel(String address) {
        return ANY_CIDR.equals(address) ? "any" : address;
    }

    private static boolean matches(FirewallPolicy p, String text) {
        return Arrays.asList(p.getName(), anyLabel(p.getSource()), anyLabel(p.getDestination()), p.getPorts(),
                        p.getDescription()).stream()
                .anyMatch(v -> v != null && v.toLowerCase(Locale.ROOT).contains(text));
    }
}
