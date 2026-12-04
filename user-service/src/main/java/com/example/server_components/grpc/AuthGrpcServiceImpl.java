package com.example.server_components.grpc;

import com.example.grpc.auth.*;
import com.example.server_components.repository.UserRepository;
import com.example.server_components.security.JwtService;
import io.grpc.Status;
import io.grpc.stub.StreamObserver;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class AuthGrpcServiceImpl extends AuthServiceGrpc.AuthServiceImplBase {

    private final UserRepository userRepository;
    private final JwtService jwtService;

    public AuthGrpcServiceImpl(UserRepository userRepository, JwtService jwtService) {
        this.userRepository = userRepository;
        this.jwtService = jwtService;
    }

    @Override
    public void validateToken(ValidateTokenRequest request, StreamObserver<ValidateTokenResponse> responseObserver) {
        String rawToken = request.getToken();
        if (rawToken.startsWith("Bearer ")) {
            rawToken = rawToken.substring(7).trim();
        }

        try {
            Claims claims = jwtService.parseClaims(rawToken);
            Long userId = Long.parseLong(claims.getSubject());
            boolean exists = userRepository.existsById(userId);

            @SuppressWarnings("unchecked")
            List<String> roles = claims.get("roles", List.class);

            ValidateTokenResponse.Builder builder = ValidateTokenResponse.newBuilder()
                    .setIsValid(exists)
                    .setUserId(String.valueOf(userId));
            if (exists && roles != null) {
                builder.addAllRoles(roles);
            }

            responseObserver.onNext(builder.build());
            responseObserver.onCompleted();
        } catch (JwtException | IllegalArgumentException ex) {
            responseObserver.onNext(ValidateTokenResponse.newBuilder().setIsValid(false).build());
            responseObserver.onCompleted();
        }
    }

    @Override
    public void validateUser(ValidateUserRequest request, StreamObserver<ValidateUserResponse> responseObserver) {
        Long authUserId = RBACServerInterceptor.AUTH_USER_ID_CTX.get();
        String authUserRole = RBACServerInterceptor.AUTH_USER_ROLE_CTX.get();

        if (authUserId == null || authUserRole == null) {
            responseObserver.onError(Status.UNAUTHENTICATED
                    .withDescription("Authentication context is missing")
                    .asRuntimeException());
            return;
        }

        long targetUserId = request.getUserId() > 0 ? request.getUserId() : authUserId;
        boolean targetExists = userRepository.existsById(targetUserId);

        ValidateUserResponse response = ValidateUserResponse.newBuilder()
                .setExists(targetExists)
                .setRole(authUserRole)
                .setAuthenticatedUserId(authUserId)
                .build();

        responseObserver.onNext(response);
        responseObserver.onCompleted();
    }
}