package com.example.server_components.grpc;

import io.grpc.Server;
import io.grpc.ServerBuilder;
import io.grpc.ServerInterceptors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;

import java.io.IOException;

@Component
public class GrpcServerRunner implements SmartLifecycle {

    private final int grpcPort;
    private final AuthGrpcServiceImpl authGrpcService;
    private final RBACServerInterceptor rbacServerInterceptor;
    private Server server;
    private volatile boolean running = false;

    public GrpcServerRunner(@Value("${grpc.server.port:50051}") int grpcPort,
                            AuthGrpcServiceImpl authGrpcService,
                            RBACServerInterceptor rbacServerInterceptor) {
        this.grpcPort = grpcPort;
        this.authGrpcService = authGrpcService;
        this.rbacServerInterceptor = rbacServerInterceptor;
    }

    @Override
    public void start() {
        try {
            server = ServerBuilder.forPort(grpcPort)
                    .addService(ServerInterceptors.intercept(authGrpcService, rbacServerInterceptor))
                    .build()
                    .start();
            running = true;
        } catch (IOException e) {
            throw new IllegalStateException("Failed to start gRPC server on port " + grpcPort, e);
        }
    }

    @Override
    public void stop() {
        if (server != null) {
            server.shutdown();
        }
        running = false;
    }

    @Override
    public boolean isRunning() {
        return running;
    }
}