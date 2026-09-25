package com.example.smartmall.catalog.application;

import com.example.smartmall.catalog.domain.AttributeRepository;
import com.example.smartmall.catalog.domain.ManagedAttribute;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AttributeAdministrationService {

    private final AttributeRepository repository;

    public AttributeAdministrationService(AttributeRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public List<ManagedAttribute> list() {
        return repository.findAllManaged();
    }
}
