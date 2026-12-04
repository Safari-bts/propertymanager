package com.brightsafari.propertymanager.tenant;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
public class TenantInterceptor implements HandlerInterceptor {

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        // Simulate logged-in user via header for Phase 3
        String header = request.getHeader("X-Landlord-Id");
        
        if (header != null && !header.isEmpty()) {
            TenantContext.setTenantId(Long.valueOf(header));
        }
        
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        // Always clean up the ThreadLocal so the next request is clean
        TenantContext.clear();
    }
}