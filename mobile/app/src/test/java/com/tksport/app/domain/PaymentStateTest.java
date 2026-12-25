package com.tksport.app.domain;
import com.tksport.app.domain.model.ApiModels.Payment;
import org.junit.Test;
import static org.junit.Assert.*;
public class PaymentStateTest {
    private Payment order(String status) { return new Payment(1,"ORD",status,"",100,true); }
    @Test public void onlyUnfinishedOrdersOfferPayment() {
        assertTrue(order("Cart · Unpaid").canPay());
        assertTrue(order("Pending · Pending").canPay());
        for(String state:new String[]{"Paid","Paid · Pending","Cancelled · Unpaid","Expired · Pending","Completed","Refunded","unknown"})
            assertFalse(state,order(state).canPay());
    }
}
