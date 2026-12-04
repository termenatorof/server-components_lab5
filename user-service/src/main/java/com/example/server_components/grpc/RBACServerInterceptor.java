package com.example.server_components.grpc;

import com.example.server_components.security.JwtService;
import io.grpc.*;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

@Component
public class RBACServerInterceptor implements ServerInterceptor {

    public static final Metadata.Key<String> AUTHORIZATION_KEY =
            Metadata.Key.of("authorization", Metadata.ASCII_STRING_MARSHALLER);

    public static final Context.Key<Long> AUTH_USER_ID_CTX = Context.key("authUserId");
    public static final Context.Key<String> AUTH_USER_ROLE_CTX = Context.key("authUserRole");

    private final JwtService jwtService;
    private final Map<String, List<String>> methodRolesMap = Map.of(
            "auth.AuthService/ValidateUser", List.of("user", "auditor", "admin")
    );

    public RBACServerInterceptor(JwtService jwtService) {
        this.jwtService = jwtService;
    }

    @Override
    public <ReqT, RespT> ServerCall.Listener<ReqT> interceptCall(
            ServerCall<ReqT, RespT> call,
            Metadata headers,
            ServerCallHandler<ReqT, RespT> next) {

        String methodName = call.getMethodDescriptor().getFullMethodName();
        List<String> requiredRoles = methodRolesMap.getOrDefault(methodName, List.of());

        if (requiredRoles.isEmpty()) {
            return next.startCall(call, headers);
        }

        String rawAuth = headers.get(AUTHORIZATION_KEY);
        if (rawAuth == null || !rawAuth.startsWith("Bearer ")) {
            call.close(Status.UNAUTHENTICATED.withDescription("Missing or invalid Bearer token in gRPC metadata"), new Metadata());
            return new ServerCall.Listener<>() {};
        }

        try {
            String token = rawAuth.substring(7).trim();
            Claims claims = jwtService.parseClaims(token);
            Long userId = Long.parseLong(claims.getSubject());

            @SuppressWarnings("unchecked")
            List<String> roles = claims.get("roles", List.class);
            String role = (roles != null && !roles.isEmpty()) ? roles.get(0) : "";

            if (!requiredRoles.contains(role)) {
                call.close(Status.PERMISSION_DENIED.withDescription("Access denied by gRPC RBAC Interceptor"), new Metadata());
                return new ServerCall.Listener<>() {};
            }

            Context ctx = Context.current()
                    .withValue(AUTH_USER_ID_CTX, userId)
                    .withValue(AUTH_USER_ROLE_CTX, role);
            return Contexts.interceptCall(ctx, call, headers, next);

        } catch (JwtException | IllegalArgumentException ex) {
            call.close(Status.UNAUTHENTICATED.withDescription("Invalid or expired JWT token"), new Metadata());
            return new ServerCall.Listener<>() {};
        }
    }
}