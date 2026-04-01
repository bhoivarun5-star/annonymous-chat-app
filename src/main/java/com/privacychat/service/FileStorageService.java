package com.privacychat.service;

import com.privacychat.config.AppProperties;
import com.privacychat.dto.upload.UploadResponse;
import com.privacychat.exception.ApiException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Service
public class FileStorageService {

    private static final Set<String> ALLOWED_PREFIXES = Set.of("image/", "video/");
    private static final Set<String> ALLOWED_DOCUMENTS = Set.of(
        "application/pdf",
        "text/plain",
        "application/msword",
        "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        "application/vnd.ms-excel",
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        "application/vnd.ms-powerpoint",
        "application/vnd.openxmlformats-officedocument.presentationml.presentation"
    );

    private final Path uploadDir;

    public FileStorageService(AppProperties properties) throws IOException {
        this.uploadDir = Path.of(properties.uploadDir()).toAbsolutePath().normalize();
        Files.createDirectories(uploadDir);
    }

    public UploadResponse store(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "File is required");
        }

        String mimeType = file.getContentType() == null ? "" : file.getContentType().toLowerCase(Locale.ROOT);
        boolean allowed = ALLOWED_PREFIXES.stream().anyMatch(mimeType::startsWith) || ALLOWED_DOCUMENTS.contains(mimeType);
        if (!allowed) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Unsupported file type");
        }

        String extension = extractExtension(file.getOriginalFilename());
        String fileName = UUID.randomUUID() + extension;
        Path target = uploadDir.resolve(fileName).normalize();

        try {
            file.transferTo(target);
        } catch (IOException ex) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Unable to store file");
        }

        return new UploadResponse("/uploads/" + fileName, fileName, mimeType, file.getSize());
    }

    private String extractExtension(String originalFilename) {
        if (originalFilename == null || !originalFilename.contains(".")) {
            return "";
        }
        return originalFilename.substring(originalFilename.lastIndexOf('.'));
    }
}
