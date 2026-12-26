package com.dellivery.ndr.web;

import com.dellivery.ndr.conversation.ConversationService;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/** The customer's chat. The unguessable conversation id is the access link. */
@RestController
@RequestMapping("/api/chat/{id}")
public class ChatController {
    public record Message(String text) {}

    private final JdbcClient jdbc;
    private final ConversationService conversations;

    public ChatController(JdbcClient jdbc, ConversationService conversations) {
        this.jdbc = jdbc;
        this.conversations = conversations;
    }

    @GetMapping
    public List<Map<String, Object>> messages(@PathVariable UUID id) {
        return jdbc.sql("select sender, body, created_at from message where conversation_id = ? order by id")
                .param(id).query().listOfRows();
    }

    @PostMapping
    public void send(@PathVariable UUID id, @RequestBody Message message) {
        String text = message.text() == null ? "" : message.text().trim();
        if (text.isEmpty() || text.length() > 1000) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        try {
            conversations.receive(id, text);
        } catch (NoSuchElementException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
    }
}
