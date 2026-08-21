package com.example.backed.sales;

import com.example.backed.auth.AppUser;
import com.example.backed.auth.AuthService;
import com.example.backed.auth.UserRole;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/sales/businesses")
public class BusinessManagementController {

    private final AuthService authService;
    private final BusinessRecordService businessService;

    public BusinessManagementController(AuthService authService, BusinessRecordService businessService) {
        this.authService = authService;
        this.businessService = businessService;
    }

    @GetMapping
    public BusinessListResponse list(
            @RequestHeader("Authorization") String authorization,
            @RequestParam(defaultValue = "ALL") String status,
            @RequestParam(required = false) LocalDate startDate,
            @RequestParam(required = false) LocalDate endDate
    ) {
        AppUser user = requireSalesperson(authorization);
        LocalDate selectedEndDate = endDate == null ? LocalDate.now() : endDate;
        LocalDate selectedStartDate = startDate == null ? selectedEndDate.minusDays(29) : startDate;
        validateRange(selectedStartDate, selectedEndDate);
        List<BusinessRecordService.BusinessRecord> all = businessService.listLatest(
                user.id(), "ALL", selectedStartDate, selectedEndDate);
        List<BusinessRecordService.BusinessRecord> records = switch (status.toUpperCase()) {
            case "OPEN" -> all.stream().filter(record -> !record.completed()).toList();
            case "COMPLETED" -> all.stream().filter(BusinessRecordService.BusinessRecord::completed).toList();
            default -> all;
        };
        int openCount = (int) all.stream().filter(record -> !record.completed()).count();
        int completedCount = all.size() - openCount;
        BigDecimal totalAmount = all.stream().map(BusinessRecordService.BusinessRecord::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal totalContribution = all.stream().map(BusinessRecordService.BusinessRecord::contributionAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new BusinessListResponse(selectedStartDate, selectedEndDate, records, all.size(), openCount, completedCount, totalAmount, totalContribution);
    }

    @PatchMapping("/{businessKey}/completion")
    public BusinessRecordService.BusinessRecord changeCompletion(
            @RequestHeader("Authorization") String authorization,
            @PathVariable String businessKey,
            @RequestBody CompletionRequest request
    ) {
        AppUser user = requireSalesperson(authorization);
        return businessService.appendCompletion(user.id(), businessKey, request.completed());
    }

    /** 删除当前业务员自己录入的业务及其全部历史版本。 */
    @DeleteMapping("/{businessKey}")
    public void deleteBusiness(
            @RequestHeader("Authorization") String authorization,
            @PathVariable String businessKey
    ) {
        AppUser user = requireSalesperson(authorization);
        businessService.deleteBusiness(user.id(), businessKey);
    }

    private AppUser requireSalesperson(String authorization) {
        AppUser user = authService.requireUser(authorization);
        if (user.role() != UserRole.SALESPERSON) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "只有业务员可以管理自己的业务");
        }
        return user;
    }

    private void validateRange(LocalDate startDate, LocalDate endDate) {
        if (startDate.isAfter(endDate)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "开始日期不能晚于结束日期");
        }
        if (startDate.isBefore(endDate.minusYears(5))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "业务查询时间范围不能超过五年");
        }
    }

    public record CompletionRequest(boolean completed) {}

    public record BusinessListResponse(
            LocalDate startDate,
            LocalDate endDate,
            List<BusinessRecordService.BusinessRecord> records,
            int totalCount,
            int openCount,
            int completedCount,
            BigDecimal totalAmount,
            BigDecimal totalContribution
    ) {}
}
