package com.example.smartmall.catalog.domain;

import java.util.List;

public interface AttributeRepository {

    List<ManagedAttribute> findAllManaged();
}
