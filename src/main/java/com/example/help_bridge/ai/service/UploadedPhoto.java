package com.example.help_bridge.ai.service;

import org.springframework.util.MimeType;

record UploadedPhoto(String fileName, MimeType mimeType, byte[] bytes) {
}
