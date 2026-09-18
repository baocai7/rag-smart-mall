package com.example.smartmall.bootstrap.web;

import com.example.smartmall.shared.error.ApiErrorResponse;
import com.example.smartmall.shared.error.ErrorCode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;

@Component
public class ApiErrorWriter {

    private final ObjectMapper objectMapper;
    private final ErrorHttpStatusMapper statusMapper;

    public ApiErrorWriter(ObjectMapper objectMapper, ErrorHttpStatusMapper statusMapper) {
        this.objectMapper = objectMapper;
        this.statusMapper = statusMapper;
    }

    public void write(HttpServletResponse response, ErrorCode errorCode, String message)
            throws IOException {
        response.setStatus(statusMapper.status(errorCode).value());
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        objectMapper.writeValue(
                response.getOutputStream(),
                ApiErrorResponse.of(errorCode, message));
    }
}
