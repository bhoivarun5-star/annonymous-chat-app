package com.privacychat.dto.upload;

public record UploadResponse(
    String url,
    String fileName,
    String mimeType,
    long size
) {}
