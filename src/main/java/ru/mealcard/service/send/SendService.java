package ru.mealcard.service.send;

import lombok.Getter;
import ru.mealcard.Base;
import ru.mealcard.exception.request.InvalidRequestException;
import ru.mealcard.metrics.MetricsRegistry;
import ru.mealcard.service.responseDTO.ResponseDTO;
import ru.mealcard.service.send.dto.SendRequestDTO;
import ru.mealcard.service.validator.FileValidator;
import ru.mealcard.service.validator.RequestValidator;
import ru.mealcard.utils.send_models.Sender;
import ru.mealcard.utils.send_models.SenderFabric;

import java.nio.file.Files;
import java.nio.file.Path;

public class SendService extends Base {

    @Getter
    private static final SendService instance = new SendService();

    private final SenderFabric senderFabric = SenderFabric.getInstance();
    private final RequestValidator requestValidator = RequestValidator.getInstance();
    private final FileValidator fileValidator = FileValidator.getInstance();

    private SendService() {}

    public ResponseDTO process(SendRequestDTO requestDTO) {
        requestValidator.validateSend(requestDTO);

        Path file = getConfig().getOutputDir().resolve(requestDTO.getFilename());
        if (!Files.exists(file)) {
            throw new InvalidRequestException("File not found: " + requestDTO.getFilename());
        }

        fileValidator.validate(file);

        String channel = toMetricChannel(requestDTO.getTypeSend());
        Sender sender = senderFabric.get(requestDTO.getTypeSend());
        try {
            sender.send(file, requestDTO.getMeta());
            MetricsRegistry.getInstance()
                    .counter("itone_generator_send_total", "channel", channel, "result", "success")
                    .increment();
        } catch (RuntimeException e) {
            MetricsRegistry.getInstance()
                    .counter("itone_generator_send_total", "channel", channel, "result", "error")
                    .increment();
            throw e;
        }

        ResponseDTO response = new ResponseDTO();
        response.setStatus("SUCCESS");
        response.setFilename(requestDTO.getFilename());
        return response;
    }

    private String toMetricChannel(ru.mealcard.utils.send_models.TypeSend typeSend) {
        if (typeSend == null) {
            return "unknown";
        }
        return switch (typeSend) {
            case CHUNK -> "chunked";
            case MULTIPART -> "multipart";
            case GRPC -> "grpc";
        };
    }
}