package com.rescue.controller;

import com.rescue.common.Api;
import com.rescue.common.Problem;
import com.rescue.security.Principal;
import com.rescue.service.AuditService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import org.springframework.web.util.DisconnectedClientHelper;

@RestControllerAdvice
public class ApiAdvice {
    private static final Logger LOG = LoggerFactory.getLogger(ApiAdvice.class);
    private final AuditService audit;
    public ApiAdvice(AuditService audit) { this.audit = audit; }

    @ExceptionHandler(Problem.class)
    ResponseEntity<Api<Void>> business(Problem e,HttpServletRequest request) {
        failure(request);
        return error(e.status(),e.code(),e.getMessage());
    }

    @ExceptionHandler({MethodArgumentNotValidException.class,HttpMessageNotReadableException.class,
            MethodArgumentTypeMismatchException.class,MissingServletRequestPartException.class})
    ResponseEntity<Api<Void>> input(HttpServletRequest request) {
        failure(request);
        return error(HttpStatus.BAD_REQUEST,"INVALID","输入格式或必填项有误");
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    ResponseEntity<Api<Void>> oversized(HttpServletRequest request) {
        failure(request);
        return error(HttpStatus.CONTENT_TOO_LARGE,"UPLOAD_TOO_LARGE","上传超过大小限制");
    }

    @ExceptionHandler(PessimisticLockingFailureException.class)
    ResponseEntity<Api<Void>> lockConflict(HttpServletRequest request) {
        failure(request);
        return error(HttpStatus.CONFLICT,"CONCURRENT_CHANGE","记录正在变更，请刷新后再试");
    }

    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<Api<Void>> forbidden(HttpServletRequest request) {
        failure(request);
        return error(HttpStatus.FORBIDDEN,"FORBIDDEN","当前账号无权执行此操作");
    }

    @ExceptionHandler(NoResourceFoundException.class)
    ResponseEntity<Api<Void>> missing() { return error(HttpStatus.NOT_FOUND,"NOT_FOUND","资源不存在"); }

    @ExceptionHandler({org.springframework.web.HttpRequestMethodNotSupportedException.class,
            org.springframework.web.HttpMediaTypeNotSupportedException.class})
    ResponseEntity<Api<Void>> unsupported(org.springframework.web.ErrorResponse e) {
        return ResponseEntity.status(e.getStatusCode()).body(Api.error("UNSUPPORTED","请求方法或内容类型不支持"));
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<Api<Void>> unexpected(Exception e,HttpServletRequest request,HttpServletResponse response) {
        if (DisconnectedClientHelper.isClientDisconnectedException(e)) return null;
        LOG.error("Application request failed ({})",e.getClass().getSimpleName());
        if (response.isCommitted()) return null;
        failure(request);
        return error(HttpStatus.INTERNAL_SERVER_ERROR,"SERVER_ERROR","处理失败，请稍后重试");
    }

    private void failure(HttpServletRequest request) {
        String path = request.getRequestURI();
        if ("GET".equals(request.getMethod())) return;
        String event;
        String module = "SYSTEM";
        if (path.equals("/api/auth/login")) event = "LOGIN";
        else if (path.equals("/api/auth/register")) event = "REGISTER";
        else if (path.equals("/api/me/identity")) event = "BIND_IDENTITY";
        else if (path.equals("/api/me/password")) event = "CHANGE_PASSWORD";
        else if (path.startsWith("/api/admin/service/") || path.startsWith("/api/volunteer/service/")) {
            module = "VOLUNTEER";
            event = "VOLUNTEER_SERVICE_MUTATION";
        } else if (path.startsWith("/api/admin/backups")) event = "CREATE_BACKUP";
        else if (path.startsWith("/api/inventory/") || path.startsWith("/api/admin/stock/")) {
            module = "INVENTORY";
            event = "INVENTORY_MUTATION";
        } else if (path.startsWith("/api/me/adoption/") || path.startsWith("/api/admin/adoption/") || path.startsWith("/api/adoption/tasks/")) {
            module = "ADOPTION";
            event = "ADOPTION_MUTATION";
        } else if (path.startsWith("/api/staff/animals/")) {
            module = "ANIMAL";
            event = "ANIMAL_MUTATION";
        } else if (path.equals("/api/me/volunteer/applications") || path.startsWith("/api/admin/volunteer/")) {
            module = "VOLUNTEER";
            if (path.endsWith("/review")) event = "REVIEW_VOL_APPLICATION";
            else if (path.endsWith("/revoke")) event = "REVOKE_VOL_QUALIFICATION";
            else event = "SUBMIT_VOL_APPLICATION";
        } else if (path.startsWith("/api/admin/")) event = "ADMIN_MUTATION";
        else return;
        var auth = SecurityContextHolder.getContext().getAuthentication();
        Long actor = auth != null && auth.getPrincipal() instanceof Principal p ? p.id() : null;
        try {
            audit.failure(actor,module,event);
        } catch (RuntimeException unavailable) {
            LOG.warn("Failure audit unavailable ({})",unavailable.getClass().getSimpleName());
        }
    }

    private static ResponseEntity<Api<Void>> error(HttpStatus status,String code,String message) {
        return ResponseEntity.status(status).body(Api.error(code,message));
    }
}
