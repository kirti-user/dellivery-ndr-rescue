package com.dellivery.ndr.conversation;

import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/** Test hooks. Present only when EVAL_HOOKS_ENABLED=true. */
@RestController
@RequestMapping("/api/eval/conversations")
@ConditionalOnProperty(name = "app.eval-hooks-enabled", havingValue = "true")
public class EvalController {
    public record StartRequest(String awb, String tms_api_key) {}
    public record MessageRequest(String text) {}

    private final ConversationService conversations;

    public EvalController(ConversationService conversations) {
        this.conversations = conversations;
    }

    @PostMapping
    public Map<String, Object> start(@RequestBody StartRequest request) {
        if (request.awb() == null || request.tms_api_key() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "awb and tms_api_key are required");
        }
        try {
            var started = conversations.start(request.awb(), request.tms_api_key());
            return Map.of("conversation_id", started.conversationId(), "messages", wrap(started.messages()));
        } catch (NoSuchElementException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, e.getMessage());
        }
    }

    @PostMapping("/{id}/messages")
    public Map<String, Object> message(@PathVariable UUID id, @RequestBody MessageRequest request) {
        try {
            return Map.of("messages", wrap(conversations.receive(id, request.text())));
        } catch (NoSuchElementException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, e.getMessage());
        }
    }

    private static List<Map<String, String>> wrap(List<String> texts) {
        return texts.stream().map(t -> Map.of("text", t)).toList();
    }
}
