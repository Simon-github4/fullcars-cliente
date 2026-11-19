package dtos;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Como se aplico un pago (GET /payments/{id}/application): cuadre, ventas cubiertas con su saldo antes y despues,
 * metodos y saldo a favor generado. Cuadre: cashReceived + creditUsed = appliedToSales + creditGenerated + unapplied.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@JsonIgnoreProperties(ignoreUnknown = true)
public class PaymentApplicationResponse {

    private Long paymentId;
    private LocalDate date;
    private String description;

    private Long customerId;
    private String customerName;
    private String customerCuit;
    private String customerDni;
    private String customerAddress;
    private boolean customerEsCompania;

    private BigDecimal cashReceived;
    private BigDecimal creditUsed;
    private BigDecimal appliedToSales;
    private BigDecimal creditGenerated;
    private BigDecimal unapplied;

    /** De la mas vieja a la mas nueva. */
    private List<SaleApplication> sales;
    private List<MethodApplication> methods;
    private List<GeneratedCredit> generatedCredits;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class SaleApplication {
        private Long saleId;
        private LocalDate date;
        private String saleNumber;
        private String comprobante;
        private String cae;
        private boolean anulada;
        private BigDecimal total;
        private BigDecimal balanceBefore;
        private BigDecimal applied;
        private BigDecimal balanceAfter;
        private BigDecimal balanceToday;
        private List<Part> parts;
        private List<OtherPayment> laterPayments;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class MethodApplication {
        private Long splitId;
        private String method;
        private String reference;
        private BigDecimal amount;
        private boolean credit;
        private Long creditId;
        private List<SaleAmount> sales;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Part {
        private String method;
        private String reference;
        private BigDecimal amount;
        private boolean credit;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class SaleAmount {
        private Long saleId;
        private BigDecimal amount;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class OtherPayment {
        private Long paymentId;
        private LocalDate date;
        private BigDecimal amount;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class GeneratedCredit {
        private Long creditId;
        private BigDecimal amount;
        private BigDecimal amountUsed;
        private BigDecimal remaining;
        private List<Long> usedInPayments;
    }
}
