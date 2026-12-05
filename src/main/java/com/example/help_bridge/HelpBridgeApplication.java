package com.example.help_bridge;

import org.springframework.ai.model.google.genai.autoconfigure.chat.GoogleGenAiChatAutoConfiguration;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;

// AiConfiguration wires the provider only when the Gemini API key is present.
@SpringBootApplication(exclude = GoogleGenAiChatAutoConfiguration.class)
@EnableAsync
public class HelpBridgeApplication {

	public static void main(String[] args) {
		SpringApplication.run(HelpBridgeApplication.class, args);
	}

}
