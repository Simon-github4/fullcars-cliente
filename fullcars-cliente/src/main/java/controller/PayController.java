package controller;

import java.io.IOException;
import java.util.List;

import Utils.ServerException;
import data.service.ClienteRestPayments;
import dtos.MultiPaymentRequest;
import dtos.MultiPaymentResponse;
import dtos.PaymentApplicationResponse;
import dtos.PendingSalesResponse;
import dtos.SalePaymentsResponse;
import model.client.entities.Pay;

public class PayController {

	private final ClienteRestPayments payService = new ClienteRestPayments();
	
	public void delete(Long idPay) throws ServerException, IOException {
		payService.delete(idPay);
	}

	public PendingSalesResponse getPendingSales(Long customerId) throws ServerException, IOException {
		return payService.getPendingSales(customerId);
	}
	
	public MultiPaymentResponse createMultiPayment(MultiPaymentRequest request) throws ServerException, IOException {
		return payService.createMultiPayment(request);
	}

	public List<MultiPaymentResponse> searchPayments(String query) throws ServerException, IOException {
		return payService.searchPayments(query);
	}

	public PaymentApplicationResponse getApplication(Long payId) throws ServerException, IOException {
		return payService.getApplication(payId);
	}

	public SalePaymentsResponse getSalePayments(Long saleId) throws ServerException, IOException {
		return payService.getSalePayments(saleId);
	}

}
