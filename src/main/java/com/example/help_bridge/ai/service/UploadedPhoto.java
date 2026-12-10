package com.example.help_bridge.ai.service;

import java.util.Objects;
import java.util.Arrays;
import org.springframework.util.MimeType;

record UploadedPhoto(String fileName, MimeType mimeType, byte[] bytes) {

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof UploadedPhoto(var name, var type, var content)
                && Objects.equals(fileName, name) && Objects.equals(mimeType, type) && Arrays.equals(bytes, content);
    }

    @Override
    public int hashCode() {
        return Objects.hash(fileName, mimeType, Arrays.hashCode(bytes));
    }

    @Override
    public String toString() {
        return "UploadedPhoto[fileName=" + fileName + ", mimeType=" + mimeType + ", size="
                + (bytes == null ? 0 : bytes.length) + "]";
    }
}
