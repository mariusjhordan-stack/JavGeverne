package com.cronos.catalog.infrastructure.adapter.in.web;

import com.cronos.catalog.application.dto.AdvisorReply;
import com.cronos.catalog.application.dto.ChatMessage;
import com.cronos.catalog.application.port.in.AdviseCustomerUseCase;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/advisor")
public class AdvisorController {

    public record MessageRequest(@NotNull @Pattern(regexp = "user|model") String role,
                                 @NotBlank @Size(max = 1500) String text) {}

    public record ChatRequest(@NotEmpty @Size(max = 16) List<@NotNull @Valid MessageRequest> messages,
                              @Size(max = 8) String language, @Size(max = 3) String currency) {}

    private final AdviseCustomerUseCase advisor;

    public AdvisorController(AdviseCustomerUseCase advisor) {
        this.advisor = advisor;
    }

    @PostMapping("/chat")
    public AdvisorReply chat(@Valid @RequestBody ChatRequest request) {
        return advisor.chat(request.messages().stream().map(m -> new ChatMessage(m.role(), m.text())).toList(),
                request.language(), request.currency());
    }
}
