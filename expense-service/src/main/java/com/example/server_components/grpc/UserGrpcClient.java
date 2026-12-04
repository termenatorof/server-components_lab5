package com.example.server_components.grpc;

import com.example.grpc.auth.AuthServiceGrpc;
import com.example.grpc.auth.ValidateUserRequest;
import com.example.grpc.auth.ValidateUserResponse;
import com.example.server_components.exception.ApiException;
import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import jakarta.annotation.PreDestroy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
public class UserGrpcClient {

    private final ManagedChannel channel;
    private final AuthServiceGrpc.AuthServiceBlockingStub blockingStub;

    public UserGrpcClient(@Value("${user-service.grpc.host:localhost}") String host,
                          @Value("${user-service.grpc.port:50051}") int port,
                          AuthHeaderClientInterceptor authHeaderClientInterceptor) {
        this.channel = ManagedChannelBuilder.forAddress(host, port)
                .usePlaintext()
                .intercept(authHeaderClientInterceptor)
                .build();
        this.blockingStub = AuthServiceGrpc.newBlockingStub(channel);
    }

    public ValidateUserResponse validateUser(long targetUserId) {
        try {
            return blockingStub.validateUser(
                    ValidateUserRequest.newBuilder().setUserId(targetUserId).build()
            );
        } catch (StatusRuntimeException ex) {
            Status.Code code = ex.getStatus().getCode();
            String desc = ex.getStatus().getDescription() != null
                    ? ex.getStatus().getDescription()
                    : code.name();

            if (code == Status.Code.UNAUTHENTICATED) {
                throw new ApiException(HttpStatus.UNAUTHORIZED, "unauthorized", desc);
            }
            if (code == Status.Code.PERMISSION_DENIED) {
                throw new ApiException(HttpStatus.FORBIDDEN, "forbidden", desc);
            }
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "user_service_unavailable",
                    "Failed to validate user via gRPC: " + desc);
        }
    }

    @PreDestroy
    public void shutdown() {
        channel.shutdown();
    }
}