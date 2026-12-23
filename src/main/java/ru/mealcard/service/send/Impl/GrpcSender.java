package ru.mealcard.service.send.Impl;

import com.google.protobuf.ByteString;
import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import io.grpc.Metadata;
import io.grpc.netty.shaded.io.grpc.netty.GrpcSslContexts;
import io.grpc.netty.shaded.io.grpc.netty.NettyChannelBuilder;
import io.grpc.netty.shaded.io.netty.handler.ssl.SslContext;
import io.grpc.stub.MetadataUtils;
import io.grpc.stub.StreamObserver;
import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.SpanKind;
import io.opentelemetry.api.trace.StatusCode;
import io.opentelemetry.context.Scope;
import org.example.grpc.proto.FileChunk;
import org.example.grpc.proto.GrpcServiceGrpc;
import org.example.grpc.proto.ResponseGRPC;
import ru.mealcard.Base;
import ru.mealcard.exception.send.SendException;
import ru.mealcard.tracing.TracingRegistry;
import ru.mealcard.utils.send_models.Sender;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

public class GrpcSender extends Base implements Sender {
    private final ManagedChannel channel;
    private final int chunkSize;

    public GrpcSender(String host, int port, int chunkSize) throws IOException {
        /*SslContext sslContext = GrpcSslContexts.forClient()
                                   .trustManager(resource)
                                   .build();*/

        this.channel = NettyChannelBuilder
                .forAddress(host, port)
                //.sslContext(sslContext)
                .usePlaintext()
                .build();
        this.chunkSize = chunkSize;

    }

    private static class UploadContext {
        CountDownLatch latch = new CountDownLatch(1);
        String uploadId;
        Throwable error;
    }

    @Override
    public void send(Path filepath, Map<String, String> metadata) {
        TracingRegistry tracing = TracingRegistry.getInstance();
        Span span = tracing.tracer().spanBuilder("gRPC upload")
                .setSpanKind(SpanKind.CLIENT)
                .setAttribute("rpc.system", "grpc")
                .setAttribute("rpc.method", "Upload")
                .startSpan();

        try (Scope ignored = span.makeCurrent()) {
            GrpcServiceGrpc.GrpcServiceStub stub = GrpcServiceGrpc.newStub(channel);
            Metadata headers = new Metadata();
            tracing.currentTraceHeaders().forEach((key, value) ->
                    headers.put(Metadata.Key.of(key, Metadata.ASCII_STRING_MARSHALLER), value));
            stub = stub.withInterceptors(MetadataUtils.newAttachHeadersInterceptor(headers));
            UploadContext context = new UploadContext();

            StreamObserver<FileChunk> requestObserver = openStream(stub, context);
            sendChunks(filepath, metadata, requestObserver);
            requestObserver.onCompleted();

            waitForCompletion(context, filepath);
            span.setStatus(StatusCode.OK);
        } catch (SendException e) {
            span.recordException(e);
            span.setStatus(StatusCode.ERROR, e.getMessage() != null ? e.getMessage() : "gRPC send failed");
            throw e;
        } catch (Exception e) {
            span.recordException(e);
            span.setStatus(StatusCode.ERROR, e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName());
            error("gRPC send failed: {}", e.getMessage(), e);
            throw new SendException("gRPC send failed");
        } finally {
            span.end();
        }
    }

    private GrpcServiceGrpc.GrpcServiceStub createStub() {
        return GrpcServiceGrpc.newStub(channel);
    }

    private StreamObserver<FileChunk> openStream(GrpcServiceGrpc.GrpcServiceStub stub, UploadContext context) {

        StreamObserver<ResponseGRPC> responseObserver = new StreamObserver<>() {

            @Override
            public void onNext(ResponseGRPC resp) {
                info("received response: {}", resp.getStatus());
                context.uploadId = resp.getStatus();
            }

            @Override
            public void onError(Throwable t) {
                error("gRPC error: {}", t.getMessage(), t);
                context.error = t;
                context.latch.countDown();
            }

            @Override
            public void onCompleted() {
                info("Server completed upload");
                context.latch.countDown();
            }
        };

        return stub.upload(responseObserver);
    }

    private void sendChunks(Path filepath, Map<String, String> metadata,
                            StreamObserver<FileChunk> requestObserver) throws IOException {
        try (RandomAccessFile raf = new RandomAccessFile(filepath.toFile(), "r")) {
            byte[] buffer = new byte[chunkSize];
            long offset = 0;
            long totalSize = Files.size(filepath);
            int chunkNumber = 0;

            while (offset < totalSize) {
                raf.seek(offset);
                int readBytes = raf.read(buffer);
                if (readBytes == -1) break;

                boolean isLast = offset + readBytes >= totalSize;

                FileChunk chunk = FileChunk.newBuilder()
                        .setFilename(filepath.getFileName().toString())
                        .setOffset(offset)
                        .setData(ByteString.copyFrom(buffer, 0, readBytes))
                        .setIsLast(isLast)
                        .putAllMetadata(metadata)
                        .build();

                requestObserver.onNext(chunk);
                chunkNumber++;

                info("Sent chunk {}: offset={}, bytes={}, isLast={}",
                        chunkNumber, offset, readBytes, isLast);

                offset += readBytes;
            }
        }
    }

    private void waitForCompletion(UploadContext context, Path filepath)
            throws InterruptedException {
        if (!context.latch.await(30, TimeUnit.SECONDS)) {
            error("gRPC timeout after 30 seconds");
            throw new SendException("gRPC timeout sending error");
        }

        if (context.error != null) {
            error("error of sending file on gRPC {}", context.error.getMessage(), context.error);
            throw new SendException("gRPC sending error " + context.error.getMessage());
        }

        try {
            info("waiting is suceess. FileSize: " + Files.size(filepath));
        } catch (IOException e) {
            error("gRPC sending error of find object on {}", filepath, e.getMessage(), e);
            throw new SendException("gRPC error of finding size file");
        }

    }


}


