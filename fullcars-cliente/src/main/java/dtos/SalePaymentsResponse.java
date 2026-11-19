package dtos;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Pagos aplicados a una venta (GET /payments/sales/{saleId}), con el saldo antes y despues de cada uno. */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@JsonIgnoreProperties(ignoreUnknown = true)
public class SalePaymentsResponse {

    private Long saleId;
    private Long customerId;
    private String customerName;
    private LocalDate date;
    private String saleNumber;
    private String comprobante;
    private String cae;
    private boolean anulada;
    private BigDecimal total;
    private BigDecimal paid;
    private BigDecimal remaining;
    private List<PaymentEntry> payments;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class PaymentEntry {
        private Long paymentId;
        private LocalDate date;
        private String description;
        private BigDecimal balanceBefore;
        private BigDecimal applied;
        private BigDecimal balanceAfter;
        private List<PaymentApplicationResponse.Part> parts;
    }
}
