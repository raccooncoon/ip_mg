package com.ipmg.ip;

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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@org.springframework.web.bind.annotation.RequestMapping("/ips")
public class IpRecordController {
    private static final String NOT_FOUND = "기록을 찾을 수 없습니다";

    private final IpRecordService service;

    public IpRecordController(IpRecordService service) { this.service = service; }

    @GetMapping
    public String list(@RequestParam(name = "status", defaultValue = "") String status,
                       @RequestParam(name = "q", defaultValue = "") String q,
                       Model model) {
        IpStatus statusFilter = parseStatus(status);
        String text = q.trim().toLowerCase(Locale.ROOT);
        List<IpRecord> records = service.findAllSorted().stream()
                .filter(r -> statusFilter == null || r.getStatus() == statusFilter)
                .filter(r -> text.isEmpty() || matches(r, text))
                .toList();
        model.addAttribute("records", records);
        model.addAttribute("statuses", IpStatus.values());
        model.addAttribute("status", statusFilter);
        model.addAttribute("q", q.trim());
        return "ips/list";
    }

    @GetMapping("/new")
    public String newForm(@RequestParam(name = "address", defaultValue = "") String address, Model model) {
        return form(model, new IpRecordForm(address.trim(), null, null, IpStatus.IN_USE, null), null);
    }

    @PostMapping
    public String create(@Valid @ModelAttribute("form") IpRecordForm form, BindingResult result,
                         Model model, RedirectAttributes redirect) {
        if (!result.hasErrors()) {
            try {
                IpRecord saved = service.create(form);
                redirect.addFlashAttribute("message", savedMessage(form.address(), saved));
                return "redirect:/ips";
            } catch (InvalidIpException | DuplicateException e) {
                result.rejectValue("address", "address.invalid", e.getMessage());
            }
        }
        return form(model, form, null);
    }

    @GetMapping("/{id}/edit")
    public String editForm(@PathVariable Long id, Model model, RedirectAttributes redirect) {
        return service.findById(id)
                .map(r -> form(model, IpRecordForm.from(r), id))
                .orElseGet(() -> notFound(redirect));
    }

    @PostMapping("/{id}")
    public String update(@PathVariable Long id, @Valid @ModelAttribute("form") IpRecordForm form,
                         BindingResult result, Model model, RedirectAttributes redirect) {
        if (service.findById(id).isEmpty()) return notFound(redirect);
        if (!result.hasErrors()) {
            try {
                IpRecord saved = service.update(id, form);
                redirect.addFlashAttribute("message", savedMessage(form.address(), saved));
                return "redirect:/ips";
            } catch (InvalidIpException | DuplicateException e) {
                result.rejectValue("address", "address.invalid", e.getMessage());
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
        return "redirect:/ips";
    }

    private String form(Model model, IpRecordForm form, Long id) {
        model.addAttribute("form", form);
        model.addAttribute("id", id);
        model.addAttribute("statuses", IpStatus.values());
        return "ips/form";
    }

    private static String notFound(RedirectAttributes redirect) {
        redirect.addFlashAttribute("error", NOT_FOUND);
        return "redirect:/ips";
    }

    private static String savedMessage(String input, IpRecord saved) {
        IpRange parsed = IpRange.parse(saved.getAddress());
        return IpRange.wasNormalized(input, parsed) ? saved.getAddress() + "(으)로 저장했습니다" : "저장했습니다";
    }

    private static IpStatus parseStatus(String s) {
        return Arrays.stream(IpStatus.values()).filter(v -> v.name().equals(s.trim())).findFirst().orElse(null);
    }

    private static boolean matches(IpRecord r, String text) {
        return Arrays.asList(r.getAddress(), r.getOwner(), r.getPurpose(), r.getMemo()).stream()
                .anyMatch(v -> v != null && v.toLowerCase(Locale.ROOT).contains(text));
    }
}
