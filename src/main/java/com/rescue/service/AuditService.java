package com.rescue.service;

import com.rescue.mapper.SystemMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuditService {
    private final SystemMapper mapper;

    public AuditService(SystemMapper mapper) { this.mapper = mapper; }

    public void success(Long actor, String module, String event, String entity, Long id) {
        mapper.addLog(actor,module,event,entity,id,1);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void failure(Long actor, String module, String event) {
        mapper.addLog(actor,module,event,null,null,0);
    }
}

