package br.ufpb.dcx.dsc.figurinhas.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class RateLimitInterceptor implements HandlerInterceptor {

    private final Map<String, RequestInfo> requestTracker = new ConcurrentHashMap<>();
    private final int maxRequests = 10; // Máximo de 10 requests
    private final int windowMinutes = 1; // Por minuto

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        String clientIp = getClientIP(request);

        if (isRateLimited(clientIp)) {
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            response.setContentType("application/json");
            response.getWriter().write("{\"error\":\"Too many requests\",\"message\":\"Rate limit exceeded. Try again later.\"}");
            return false;
        }

        updateRequestCount(clientIp);
        return true;
    }

    private boolean isRateLimited(String clientIp) {
        RequestInfo info = requestTracker.get(clientIp);
        if (info == null) {
            return false;
        }

        LocalDateTime now = LocalDateTime.now();
        long minutesElapsed = ChronoUnit.MINUTES.between(info.windowStart, now);

        if (minutesElapsed >= windowMinutes) {
            info.windowStart = now;
            info.requestCount = 0;
            return false;
        }

        return info.requestCount >= maxRequests;
    }

    private void updateRequestCount(String clientIp) {
        requestTracker.compute(clientIp, (key, info) -> {
            if (info == null) {
                return new RequestInfo(LocalDateTime.now(), 1);
            }

            LocalDateTime now = LocalDateTime.now();
            long minutesElapsed = ChronoUnit.MINUTES.between(info.windowStart, now);

            if (minutesElapsed >= windowMinutes) {
                return new RequestInfo(now, 1);
            } else {
                info.requestCount++;
                return info;
            }
        });
    }

    private String getClientIP(HttpServletRequest request) {
        String xfHeader = request.getHeader("X-Forwarded-For");
        if (xfHeader == null) {
            return request.getRemoteAddr();
        }
        return xfHeader.split(",")[0];
    }

    private static class RequestInfo {
        LocalDateTime windowStart;
        int requestCount;

        RequestInfo(LocalDateTime windowStart, int requestCount) {
            this.windowStart = windowStart;
            this.requestCount = requestCount;
        }
    }
}
