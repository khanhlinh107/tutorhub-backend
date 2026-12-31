package com.tutorhub.audit.service;

import com.tutorhub.audit.entity.AuditEvent;
import com.tutorhub.audit.repository.AuditEventRepository;
import com.tutorhub.common.security.CurrentUser;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/** Writes audit rows in the caller's transaction. Never pass passwords, tokens or keys. */
@Service
public class AuditService {

    private final AuditEventRepository events;
    private final JsonMapper mapper;

    public AuditService(AuditEventRepository events, JsonMapper mapper) {
        this.events = events;
        this.mapper = mapper;
    }

    /** @param actor null for what the system does on its own */
    @Transactional(propagation = Propagation.MANDATORY)
    public void record(CurrentUser actor, UUID orgId, String action, String entityType, UUID entityId,
            Map<String, ?> before, Map<String, ?> after) {
        events.save(new AuditEvent(orgId, actor == null ? null : actor.userId(), action, entityType, entityId,
                json(before), json(after)));
    }

    private String json(Map<String, ?> data) {
        return data == null ? null : mapper.writeValueAsString(data);
    }
}
