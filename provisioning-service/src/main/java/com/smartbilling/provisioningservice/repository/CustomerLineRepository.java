package com.smartbilling.provisioningservice.repository;

import com.smartbilling.provisioningservice.domain.CustomerLine;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface CustomerLineRepository extends JpaRepository<CustomerLine, UUID> {
}
