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

@RestController
@RequestMapping("/time-deposits")
class TimeDepositController {

    private final TimeDepositService service;

    TimeDepositController(TimeDepositService service) {
        this.service = service;
    }

    @GetMapping
    ResponseEntity<List<TimeDepositResponse>> list(@RequestParam(defaultValue = "0") int afterId,
                                                   @RequestParam(required = false) Integer limit) {
        TimeDepositPage page = service.getPage(afterId, limit);
        ResponseEntity.BodyBuilder response = ResponseEntity.ok();
        if (page.nextAfterId() != null) {
            response.header(HttpHeaders.LINK, "<time-deposits?afterId=%d&limit=%d>; rel=\"next\""
                    .formatted(page.nextAfterId(), page.limit()));
        }
        return response.body(page.items().stream().map(TimeDepositDtoMapper::toResponse).toList());
    }

    @PostMapping("/balance-updates")
    BalanceUpdateResponse updateBalances() {
        return new BalanceUpdateResponse(service.updateAllBalances());
    }
}
