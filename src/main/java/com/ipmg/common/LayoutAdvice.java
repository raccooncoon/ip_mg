package com.ipmg.common;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/** layout.html 내비게이션이 현재 메뉴를 강조할 수 있도록 요청 경로를 모델에 넣는다. */
@ControllerAdvice
public class LayoutAdvice {
    @ModelAttribute("currentPath")
    public String currentPath(HttpServletRequest request) {
        return request.getRequestURI();
    }
}
