package com.smartbilling.billingservice.service;

import com.smartbilling.billingservice.dto.PaymentDTO;
import com.smartbilling.billingservice.exception.CustomerNotFoundException;
import com.smartbilling.billingservice.exception.PaymentNotFoundException;
import com.smartbilling.billingservice.repository.CustomerRepository;
import com.smartbilling.billingservice.repository.PaymentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.UUID;

@Service
public class PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

    private final CustomerRepository customerRepository;
    private final PaymentRepository paymentRepository;

    public PaymentService(CustomerRepository customerRepository,
                          PaymentRepository paymentRepository) {
        this.customerRepository = customerRepository;
        this.paymentRepository = paymentRepository;
    }

    /**
     * Returns the most recent payment status for the customer.
     *
     * S1: status=PAID
     * S2: status=PENDING
     * S3: status=OUTSTANDING, overdue=true when due_date is in the past
     *
     * @throws CustomerNotFoundException if the customer does not exist
     * @throws PaymentNotFoundException  if no payment record exists
     */
    public Mono<PaymentDTO> getPaymentStatus(UUID customerId) {
        return customerRepository.findById(customerId)
                .doOnSubscribe(ignored -> log.info("Fetching payment status"))
                .switchIfEmpty(Mono.error(new CustomerNotFoundException(customerId)))
                .flatMap(ignored ->
                        paymentRepository.findLatestByCustomerId(customerId)
                                .switchIfEmpty(Mono.error(new PaymentNotFoundException(customerId)))
                                .map(PaymentDTO::from)
                );
    }
}
