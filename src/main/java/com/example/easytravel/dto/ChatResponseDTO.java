package com.example.easytravel.dto;


public record ChatResponseDTO(String response, Object searchInfo) {
    public ChatResponseDTO(String response) {
        this(response, null);
    }
}
