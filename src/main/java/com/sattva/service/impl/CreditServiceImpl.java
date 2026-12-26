package com.sattva.service.impl;

import com.sattva.dto.CreditAccountDTO;
import com.sattva.exception.ResourceNotFoundException;
import com.sattva.exception.ConflictException;
import com.sattva.exception.InvalidInputException;
import com.sattva.model.*;
import com.sattva.repository.CreditRepository;
import com.sattva.repository.RetailerRepository;
import com.sattva.repository.SupplierRepository;
import com.sattva.service.CreditService;
import jakarta.transaction.Transactional;
import org.modelmapper.ModelMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

@Service
public class CreditServiceImpl implements CreditService {

    @Autowired
    private CreditRepository creditRepository;

    @Autowired
    private SupplierRepository supplierRepository;

    @Autowired
    private RetailerRepository retailerRepository;

    @Autowired
    private ModelMapper modelMapper;

    @Override
    @Transactional
    public List<CreditAccountDTO> getCreditListForSupplier(String supplierId,  String status) {

        if (!List.of("NEW", "ONGOING", "DECLINED").contains(status)) {
            throw new InvalidInputException("Unknown credit status.");
        }

        List<CreditAccount> creditListForSupplier = creditRepository.findBySupplierIdAndStatus(supplierId, status);

        return creditListForSupplier.stream()
                .map(this::convertToCreditAccountDTO)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional
    public CreditAccountDTO createCreditAccount(CreditAccountDTO creditAccountDTO) {
        if (creditAccountDTO.getSupplierId() == null || creditAccountDTO.getSupplierId().isBlank()) {
            throw new InvalidInputException("Choose a supplier.");
        }
        Retailer retailer = retailerRepository.findForUpdate(creditAccountDTO.getRetailerId())
                .orElseThrow(() -> new ResourceNotFoundException("Retailer not found with id: " + creditAccountDTO.getRetailerId()));

        Supplier supplier = supplierRepository.findById(creditAccountDTO.getSupplierId())
                .orElseThrow(() -> new ResourceNotFoundException("Supplier not found with id: " + creditAccountDTO.getSupplierId()));

        var existing = creditRepository.findFirstByRetailer_IdAndSupplier_IdOrderByCreatedAtDesc(retailer.getId(), supplier.getId());
        if (existing.isPresent()) return convertToCreditAccountDTO(existing.get());

        CreditAccount creditAccount = new CreditAccount();
        creditAccount.setSupplier(supplier);
        creditAccount.setRetailer(retailer);
        creditAccount.setRetailerName(retailer.getUser().getFullName());
        creditAccount.setStatus("NEW");
        creditAccount.setTotalOwed(0.0);
        creditAccount.setTotalPaid(0.0);
        creditAccount.setCreatedAt(LocalDateTime.now());
        creditAccount.setUpdatedAt(LocalDateTime.now());

        creditRepository.save(creditAccount);

        return modelMapper.map(creditAccount, CreditAccountDTO.class);
    }

    @Override
    @Transactional
    public CreditAccountDTO acceptCreditAccount(String supplierId, String creditAccountId) {

        CreditAccount existingCreditAccount = creditRepository.findByIdAndSupplier_Id(creditAccountId, supplierId)
                .orElseThrow(() -> new ResourceNotFoundException("Credit account " + creditAccountId + " not found for supplier " + supplierId));

        if(!existingCreditAccount.getStatus().equals("NEW")) {
            throw new ConflictException("This request already has a decision.");
        }

        existingCreditAccount.setStatus("ONGOING");
        existingCreditAccount.setUpdatedAt(LocalDateTime.now());

        creditRepository.save(existingCreditAccount);

        return convertToCreditAccountDTO(existingCreditAccount);
    }

    @Override
    @Transactional
    public CreditAccountDTO declineCreditAccount(String supplierId, String creditAccountId) {

        CreditAccount existingCreditAccount = creditRepository.findByIdAndSupplier_Id(creditAccountId, supplierId)
                .orElseThrow(() -> new ResourceNotFoundException("Credit account " + creditAccountId + " not found for supplier " + supplierId));

        if(!existingCreditAccount.getStatus().equals("NEW")) {
            throw new ConflictException("This request already has a decision.");
        }

        existingCreditAccount.setStatus("DECLINED");
        existingCreditAccount.setUpdatedAt(LocalDateTime.now());

        creditRepository.save(existingCreditAccount);

        return convertToCreditAccountDTO(existingCreditAccount);
    }

    @Override
    @Transactional
    public CreditAccountDTO getForSupplier(String supplierId, String creditId) {
        return creditRepository.findByIdAndSupplier_Id(creditId, supplierId).map(this::convertToCreditAccountDTO)
                .orElseThrow(() -> new ResourceNotFoundException("Credit request not found."));
    }

    @Override
    @Transactional
    public CreditAccountDTO getForRetailer(String retailerId, String supplierId) {
        return creditRepository.findFirstByRetailer_IdAndSupplier_IdOrderByCreatedAtDesc(retailerId, supplierId)
                .map(this::convertToCreditAccountDTO).orElse(null);
    }

    private CreditAccountDTO convertToCreditAccountDTO(CreditAccount creditAccount) {
        return modelMapper.map(creditAccount, CreditAccountDTO.class);
    }
}
