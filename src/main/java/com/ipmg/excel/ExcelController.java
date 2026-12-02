package com.ipmg.excel;

import com.ipmg.common.DuplicateException;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/data")
public class ExcelController {
    static final String SESSION_KEY = "importPreview";
    private static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmm");

    /** 화면에 보여 줄 시트 형식 안내 한 줄. */
    public record SheetFormat(String sheet, List<ExcelColumns.Column> columns) {}

    private final ExcelImportService importService;
    private final ExcelExportService exportService;

    public ExcelController(ExcelImportService importService, ExcelExportService exportService) {
        this.importService = importService;
        this.exportService = exportService;
    }

    @GetMapping
    public String index(Model model) {
        return indexView(model);
    }

    @PostMapping("/import")
    public String upload(@RequestParam(name = "file", required = false) MultipartFile file,
                         @RequestParam(name = "mode", defaultValue = "ADD") String mode,
                         HttpSession session, Model model) {
        session.removeAttribute(SESSION_KEY);
        ImportMode importMode = parseMode(mode);
        if (importMode == null) return fail(model, "가져오기 방식을 선택하세요");
        if (file == null || file.isEmpty()) return fail(model, "파일을 선택하세요");
        ImportPreview preview;
        try (InputStream in = file.getInputStream()) {
            preview = importService.preview(in, importMode);
        } catch (IOException | RuntimeException e) {
            // POI는 xlsx가 아닌 입력에 런타임 예외를 던진다. 어떤 경우든 화면 메시지로 안내한다.
            return fail(model, "엑셀(.xlsx) 파일을 읽을 수 없습니다");
        }
        session.setAttribute(SESSION_KEY, preview);
        model.addAttribute("preview", preview);
        return "data/preview";
    }

    @PostMapping("/import/confirm")
    public String confirm(HttpSession session, RedirectAttributes redirect) {
        Object stored = session.getAttribute(SESSION_KEY);
        session.removeAttribute(SESSION_KEY);
        if (!(stored instanceof ImportPreview preview)) {
            redirect.addFlashAttribute("error", "미리보기가 만료되었습니다. 다시 업로드하세요");
            return "redirect:/data";
        }
        try {
            ImportSummary summary = importService.apply(preview);
            redirect.addFlashAttribute("message",
                    "IP " + summary.ipsSaved() + "건, 정책 " + summary.policiesSaved() + "건을 저장했습니다");
        } catch (IllegalStateException | DuplicateException e) {
            redirect.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/data";
    }

    @PostMapping("/import/cancel")
    public String cancel(HttpSession session, RedirectAttributes redirect) {
        session.removeAttribute(SESSION_KEY);
        redirect.addFlashAttribute("message", "가져오기를 취소했습니다");
        return "redirect:/data";
    }

    @GetMapping("/export")
    public void export(HttpServletResponse response) throws IOException {
        response.setContentType(XLSX);
        response.setHeader(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                .filename("ipmg-" + LocalDateTime.now().format(STAMP) + ".xlsx").build().toString());
        exportService.export(response.getOutputStream());
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public String tooLarge(Model model) {
        return fail(model, "파일이 너무 큽니다 (최대 10MB)");
    }

    private String fail(Model model, String message) {
        model.addAttribute("error", message);
        return indexView(model);
    }

    private String indexView(Model model) {
        model.addAttribute("formats", List.of(
                new SheetFormat(ExcelColumns.IP_SHEET, ExcelColumns.IP_COLUMNS),
                new SheetFormat(ExcelColumns.POLICY_SHEET, ExcelColumns.POLICY_COLUMNS)));
        return "data/index";
    }

    private static ImportMode parseMode(String s) {
        try {
            return ImportMode.valueOf(s.trim());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
