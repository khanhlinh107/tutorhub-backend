package com.tutorhub.tuition.controller;

import com.tutorhub.common.security.CurrentUser;
import com.tutorhub.config.OpenApiConfig;
import com.tutorhub.tuition.dto.InvoiceDtos.BatchPreview;
import com.tutorhub.tuition.dto.InvoiceDtos.BatchRequest;
import com.tutorhub.tuition.dto.InvoiceDtos.BatchResult;
import com.tutorhub.tuition.dto.InvoiceDtos.ClassInvoicePreview;
import com.tutorhub.tuition.dto.InvoiceDtos.InvoiceDetail;
import com.tutorhub.tuition.dto.InvoiceDtos.InvoiceList;
import com.tutorhub.tuition.dto.InvoiceDtos.InvoiceRow;
import com.tutorhub.tuition.dto.InvoiceDtos.InvoiceState;
import com.tutorhub.tuition.dto.InvoiceDtos.UpdateInvoiceRequest;
import com.tutorhub.tuition.service.InvoiceBatchService;
import com.tutorhub.tuition.service.InvoiceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
@Tag(name = "Invoices", description = "FR10 - tuition invoices and debts (OWNER)")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
public class InvoiceController {

    private final InvoiceBatchService batches;
    private final InvoiceService service;

    public InvoiceController(InvoiceBatchService batches, InvoiceService service) {
        this.batches = batches;
        this.service = service;
    }

    @GetMapping("/invoices")
    @Operation(summary = "Invoices of a month with totals; without a month, everything that is still owed")
    public InvoiceList list(@AuthenticationPrincipal CurrentUser user,
            @RequestParam(required = false) YearMonth month, @RequestParam(required = false) UUID classId,
            @RequestParam(required = false) InvoiceState state, @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return service.list(user, month, classId, state, q, page, size);
    }

    @GetMapping("/invoices/preview")
    @Operation(summary = "What would be issued for a finished month, per class")
    public BatchPreview preview(@AuthenticationPrincipal CurrentUser user, @RequestParam YearMonth month) {
        return batches.preview(user, month);
    }

    @GetMapping("/invoices/preview/{classId}")
    @Operation(summary = "What would be issued for one class, per student with the lessons behind each amount")
    public ClassInvoicePreview preview(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID classId,
            @RequestParam YearMonth month) {
        return batches.preview(user, classId, month);
    }

    @PostMapping("/invoices/batch")
    @Operation(summary = "Issue or draft the invoices of several classes; repeating the request creates nothing twice")
    public BatchResult save(@AuthenticationPrincipal CurrentUser user, @Valid @RequestBody BatchRequest request) {
        return batches.save(user, request);
    }

    @GetMapping("/invoices/{id}")
    @Operation(summary = "Get an invoice with its calculation")
    public InvoiceDetail get(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id) {
        return service.get(user, id);
    }

    @GetMapping("/students/{studentId}/invoices")
    @Operation(summary = "All invoices of a student, newest first")
    public List<InvoiceRow> ofStudent(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID studentId) {
        return service.ofStudent(user, studentId);
    }

    @PatchMapping("/invoices/{id}")
    @Operation(summary = "Change the due date, or cancel the invoice with a reason")
    public InvoiceDetail update(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id,
            @Valid @RequestBody UpdateInvoiceRequest request) {
        return service.update(user, id, request);
    }
}
