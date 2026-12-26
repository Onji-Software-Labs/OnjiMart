package com.sattva.controller;

import com.sattva.dto.CreditAccountDTO;
import com.sattva.service.CreditService;
import com.sattva.util.SecurityUtil;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/credit")
@CrossOrigin
public class CreditController {

    @Autowired
    private CreditService creditService;

    @GetMapping("/{supplierId}/{status}")
    public ResponseEntity<List<CreditAccountDTO>> getCreditListForSupplier(@PathVariable String supplierId, @PathVariable String status) {
        SecurityUtil.requireOwner(supplierId);
        List<CreditAccountDTO> creditList = creditService.getCreditListForSupplier(supplierId, status);
        return ResponseEntity.ok(creditList);
    }

    @GetMapping("/supplier/{supplierId}/request/{creditId}")
    public ResponseEntity<CreditAccountDTO> getRequest(@PathVariable String supplierId, @PathVariable String creditId) {
        SecurityUtil.requireOwner(supplierId);
        return ResponseEntity.ok(creditService.getForSupplier(supplierId, creditId));
    }

    @GetMapping("/retailer/{retailerId}/supplier/{supplierId}")
    public ResponseEntity<CreditAccountDTO> getRetailerRequest(@PathVariable String retailerId, @PathVariable String supplierId) {
        SecurityUtil.requireOwner(retailerId);
        var request = creditService.getForRetailer(retailerId, supplierId);
        return request == null ? ResponseEntity.noContent().build() : ResponseEntity.ok(request);
    }

    @PostMapping("/submit")
    public ResponseEntity<CreditAccountDTO> submitCredit(@RequestBody CreditAccountDTO creditAccountDTO) {
        creditAccountDTO.setRetailerId(SecurityUtil.requireUserId());
        CreditAccountDTO creditAccount = creditService.createCreditAccount(creditAccountDTO);
        return new ResponseEntity<>(creditAccount, HttpStatus.CREATED);
    }

    @PostMapping("/{supplierId}/{creditId}/accept")
    public ResponseEntity<CreditAccountDTO> acceptCredit(@PathVariable String supplierId, @PathVariable String creditId) {
        SecurityUtil.requireOwner(supplierId);
        CreditAccountDTO acceptCreditAccount = creditService.acceptCreditAccount(supplierId, creditId);
        return new ResponseEntity<>(acceptCreditAccount, HttpStatus.OK);
    }

    @PostMapping("/{supplierId}/{creditId}/decline")
    public ResponseEntity<CreditAccountDTO> declineCredit(@PathVariable String supplierId, @PathVariable String creditId) {
        SecurityUtil.requireOwner(supplierId);
        CreditAccountDTO declinedCreditAccount = creditService.declineCreditAccount(supplierId, creditId);
        return new ResponseEntity<>(declinedCreditAccount, HttpStatus.OK);

    }
}
