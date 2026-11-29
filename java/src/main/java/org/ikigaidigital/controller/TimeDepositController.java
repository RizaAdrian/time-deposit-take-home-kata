package org.ikigaidigital.controller;

import org.ikigaidigital.domain.model.TimeDepositPage;
import org.ikigaidigital.service.TimeDepositService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** The two endpoints of src/main/resources/static/openapi.yaml. */
@RestController
@RequestMapping("/time-deposits")
class TimeDepositController {

    private final TimeDepositService service;

    TimeDepositController(TimeDepositService service) {
        this.service = service;
    }

    // A-1: one page at a time; the Link header says where the next one starts
    @GetMapping
    ResponseEntity<List<TimeDepositResponse>> list(@RequestParam(defaultValue = "0") int afterId,
                                                   @RequestParam(required = false) Integer limit) {
        TimeDepositPage page = service.getPage(afterId, limit);
        ResponseEntity.BodyBuilder response = ResponseEntity.ok();
        if (page.nextAfterId() != null) {
            // relative to the request URL (no host, no leading slash), so a path prefix added by a proxy is kept
            response.header(HttpHeaders.LINK, "<time-deposits?afterId=%d&limit=%d>; rel=\"next\""
                    .formatted(page.nextAfterId(), page.limit()));
        }
        return response.body(page.items().stream().map(TimeDepositDtoMapper::toResponse).toList());
    }

    // A-2: a POST that answers with a count, not with the updated deposits
    @PostMapping("/balance-updates")
    BalanceUpdateResponse updateBalances() {
        return new BalanceUpdateResponse(service.updateAllBalances());
    }
}
