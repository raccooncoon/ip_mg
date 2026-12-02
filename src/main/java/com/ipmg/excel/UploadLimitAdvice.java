package com.ipmg.excel;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** 멀티파트 한도 초과는 컨트롤러 선택 전에 발생하므로 컨트롤러 안이 아니라 전역에서 처리한다. */
@ControllerAdvice
public class UploadLimitAdvice {
    private final String maxFileSize;

    public UploadLimitAdvice(@Value("${spring.servlet.multipart.max-file-size:10MB}") String maxFileSize) {
        this.maxFileSize = maxFileSize;
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public String tooLarge(RedirectAttributes redirect) {
        redirect.addFlashAttribute("error", "파일이 너무 큽니다 (최대 " + maxFileSize + ")");
        return "redirect:/data";
    }
}
